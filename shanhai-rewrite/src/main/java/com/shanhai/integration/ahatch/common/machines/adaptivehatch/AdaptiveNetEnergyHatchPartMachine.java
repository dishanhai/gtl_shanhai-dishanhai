// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common.machines.adaptivehatch;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.hepdd.gtmthings.api.misc.WirelessEnergyManager;
import com.hepdd.gtmthings.utils.TeamUtil;
import com.lowdragmc.lowdraglib.LDLib;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import com.shanhai.integration.ahatch.api.NoConsumeNotifiabbleEnergyContainer;
import com.shanhai.integration.ahatch.api.adaptivenet.ActiveAdaptiveNetStatistics;
import com.shanhai.integration.ahatch.api.adaptivenet.AdaptiveSlave;
import com.shanhai.integration.ahatch.api.adaptivenet.IFrequency;
import com.shanhai.integration.ahatch.api.adaptivenet.INetEndpoint;
import com.shanhai.integration.ahatch.common.data.AHItems;
import com.shanhai.integration.ahatch.common.data.MachinesConstants;
import com.shanhai.integration.ahatch.common.machines.NetEnergyHatchPartMachine;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class AdaptiveNetEnergyHatchPartMachine extends NetEnergyHatchPartMachine implements IFrequency, INetEndpoint {
   protected static final ManagedFieldHolder MANAGED_FIELD_HOLDER = new ManagedFieldHolder(
      AdaptiveNetEnergyHatchPartMachine.class, NetEnergyHatchPartMachine.MANAGED_FIELD_HOLDER
   );
   @Persisted
   protected boolean isConnect;
   @Persisted
   protected UUID net_uuid = MachinesConstants.UUID_ZERO;
   @Persisted
   protected String name;
   @Persisted
   protected long frequency = 0L;
   AdaptiveSlave adaptiveSlave;
   private long maxEnergy = 0L;
   @Persisted
   private long voltage = 0L;
   @Persisted
   private int amps = 1;
   @Persisted
   private int setTier = 0;
   private TickableSubscription updEnergySubs;
   private TickableSubscription updNet;
   private final String special;

   public AdaptiveNetEnergyHatchPartMachine(IMachineBlockEntity holder, IO io) {
      super(holder, 0, io, 1);
      this.adaptiveSlave = new AdaptiveSlave(this, "energy");
      if (io == IO.IN) {
         this.special = "input_hatch";
      } else {
         this.special = "output_hatch";
      }
   }

   @Override
   protected NoConsumeNotifiabbleEnergyContainer createEnergyContainer(Object... args) {
      NoConsumeNotifiabbleEnergyContainer container;
      if (this.io == IO.OUT) {
         container = NoConsumeNotifiabbleEnergyContainer.emitterContainer(this, this.maxEnergy, this.voltage, this.amps);
      } else {
         container = NoConsumeNotifiabbleEnergyContainer.receiverContainer(this, this.maxEnergy, this.voltage, this.amps);
      }

      return container;
   }

   protected void reset() {
      this.voltage = 0L;
      this.amps = 1;
      this.setTier = 0;
      this.maxEnergy = 0L;
   }

   @Override
   public ManagedFieldHolder getFieldHolder() {
      return MANAGED_FIELD_HOLDER;
   }

   private void updateSubscription() {
      if (super.owner_uuid != null) {
         this.updEnergySubs = this.subscribeServerTick(this.updEnergySubs, this::updateEnergy);
      } else if (this.updEnergySubs != null) {
         this.updEnergySubs.unsubscribe();
         this.updEnergySubs = null;
      }

      if (this.frequency != 0L && this.isConnect) {
         this.updNet = this.subscribeServerTick(this.updNet, this::updateNet);
      } else if (this.updNet != null) {
         this.updNet.unsubscribe();
         this.updNet = null;
      }
   }

   private void updateNet() {
      if (this.frequency != 0L && this.net_uuid != null && !LDLib.isRemote() && Objects.requireNonNull(this.getServerLevel()).getServer().getTickCount() % 10 == 0) {
         this.adaptiveSlave.updateStatus();
      }
   }

   private void useEnergy() {
      long currentStored = this.energyContainer.getEnergyStored();
      long maxStored = this.energyContainer.getEnergyCapacity();
      long changeStored = Math.min(maxStored - currentStored, this.energyContainer.getInputVoltage() * this.energyContainer.getInputAmperage());
      if (currentStored != maxStored && WirelessEnergyManager.addEUToGlobalEnergyMap(this.owner_uuid, -changeStored, this)) {
         this.energyContainer.setEnergyStored(maxStored);
      }
   }

   private void addEnergy() {
      long currentStored = this.energyContainer.getEnergyStored();
      if (currentStored != 0L) {
         WirelessEnergyManager.addEUToGlobalEnergyMap(this.owner_uuid, currentStored, this);
         this.energyContainer.setEnergyStored(0L);
      }
   }

   private void updateEnergy() {
      if (super.owner_uuid != null) {
         if (((NoConsumeNotifiabbleEnergyContainer)this.energyContainer).owner_uuid == null) {
            ((NoConsumeNotifiabbleEnergyContainer)this.energyContainer).owner_uuid = this.owner_uuid;
         }

         if (this.io == IO.IN) {
            this.useEnergy();
         } else {
            this.addEnergy();
         }
      }
   }

   @Override
   public InteractionResult onUse(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      ItemStack is = player.getItemInHand(hand);
      if (!is.isEmpty()) {
         if (is.is(GTItems.TOOL_DATA_STICK.get())) {
            this.owner_uuid = player.getUUID();
            ((NoConsumeNotifiabbleEnergyContainer)this.energyContainer).owner_uuid = player.getUUID();
            if (LDLib.isClient()) {
               player.sendSystemMessage(Component.translatable("gtmthings.machine.wireless_energy_hatch.tooltip.bind", new Object[]{TeamUtil.GetName(player)}));
            }

            this.updateSubscription();
            return InteractionResult.SUCCESS;
         }

         if (is.is(AHItems.TOOL_NET_DATA_STICK.get())) {
            this.bindNetUUID(is, player);
            return InteractionResult.SUCCESS;
         }
      }

      return InteractionResult.PASS;
   }

   @Override
   public boolean onLeftClick(Player player, Level world, InteractionHand hand, BlockPos pos, Direction direction) {
      ItemStack is = player.getItemInHand(hand);
      if (is.isEmpty()) {
         return false;
      } else if (is.is(GTItems.TOOL_DATA_STICK.get())) {
         this.owner_uuid = null;
         ((NoConsumeNotifiabbleEnergyContainer)this.energyContainer).owner_uuid = null;
         if (LDLib.isClient()) {
            player.sendSystemMessage(Component.translatable("gtmthings.machine.wireless_energy_hatch.tooltip.unbind"));
         }

         this.updateSubscription();
         return true;
      } else if (is.is(AHItems.TOOL_NET_DATA_STICK.get())) {
         this.setNetUUID(MachinesConstants.UUID_ZERO);
         this.setFrequency(0L);
         if (LDLib.isClient()) {
            player.sendSystemMessage(Component.translatable("gtmadvancedhatch.machine.adaptive.clear_data"));
         }

         return true;
      } else {
         return false;
      }
   }

   public int getTier() {
      return this.setTier;
   }

   private void updateMultiMachine() {
      try {
         Level level = this.getLevel();

         for (BlockPos pos : this.controllerPositions) {
            if (level instanceof ServerLevel && level.isLoaded(pos) && MetaMachine.getMachine(level, pos) instanceof IMultiController controller) {
               controller.onPartUnload();
               controller.onStructureFormed();
            }
         }
      } catch (Exception var6) {
      }
   }

   private void bindNetUUID(ItemStack is, LivingEntity player) {
      if (is.hasTag()) {
         assert is.getTag() != null;

         this.net_uuid = is.getTag().getUUID("adaptive_net_uuid");
         this.name = is.getTag().getString("adaptive_net_name");
         this.frequency = is.getTag().getLong("adaptive_net_frequency");
      }

      this.setConnect(this.adaptiveSlave.setUUIDAndFrequency(this.net_uuid, this.frequency));
      if (LDLib.isClient() && player instanceof Player p) {
         p.displayClientMessage(Component.translatable("gtmadvancedhatch.machine.adaptive.export_data", new Object[]{this.name}), true);
      }
   }

   @Override
   public void onMachinePlaced(@Nullable LivingEntity placer, ItemStack stack) {
      if (placer instanceof Player player) {
         UUID uuid = TeamUtil.getTeamUUID(player.getUUID());
         this.setUUID(uuid);
         ((NoConsumeNotifiabbleEnergyContainer)this.energyContainer).setOwner_uuid(uuid);
         ItemStack offhandItem = player.getOffhandItem();
         if (offhandItem.is(AHItems.TOOL_NET_DATA_STICK.get()) && offhandItem.hasTag()) {
            this.bindNetUUID(offhandItem, player);
         }

         this.updateSubscription();
      }
   }

   @Override
   public void onLoad() {
      super.onLoad();
      this.updateSubscription();
      if (this.getLevel() instanceof ServerLevel serverLevel) {
         serverLevel.getServer().tell(new TickTask(0, () -> this.adaptiveSlave.setUUIDAndFrequency(this.net_uuid, this.frequency)));
      }
   }

   public void onUnload() {
      super.onUnload();
      ActiveAdaptiveNetStatistics.decrement("energy", this.frequency, this.net_uuid, this.special, this.getBlockPos());
   }

   public UUID getUUID() {
      return this.owner_uuid;
   }

   public void setUUID(UUID uuid) {
      this.owner_uuid = uuid;
   }

   public void setNetUUID(UUID uuid) {
      this.net_uuid = uuid;
      this.setConnect(this.adaptiveSlave.setUUIDAndFrequency(this.net_uuid, this.frequency));
   }

   @Override
   public void setFrequency(long frequency) {
      this.frequency = frequency;
      this.setConnect(this.adaptiveSlave.setUUIDAndFrequency(this.net_uuid, this.frequency));
   }

   public void setConnect(boolean connect) {
      this.isConnect = connect && this.adaptiveSlave.isConnected();
      if (this.isConnect) {
         this.updateMultiMachine();
         this.updateSubscription();
      } else {
         this.reset();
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

   @Nullable
   @Override
   public Supplier<? extends CompoundTag> getData() {
      return null;
   }

   @Override
   public boolean encodeData(CompoundTag tag) {
      boolean flag = false;
      CompoundTag key = (CompoundTag)tag.get("net_key");
      if (key != null && !key.isEmpty()) {
         ActiveAdaptiveNetStatistics.decrement("energy", this.frequency, this.net_uuid, this.special, this.getBlockPos());
         this.frequency = key.getLong("adaptive_net_frequency");
         this.net_uuid = key.getUUID("adaptive_net_uuid");
         flag = true;
      }

      String s_tag = this.io == IO.OUT ? "data0" : "data1";
      AdaptiveNetEnergyTerminal.AdaptiveData adaptiveData = AdaptiveNetEnergyTerminal.AdaptiveData.fromTag((CompoundTag)tag.get(s_tag));
      if (this.maxEnergy != adaptiveData.maxEnergy
         || this.amps != adaptiveData.amps
         || this.voltage != adaptiveData.voltage
         || this.setTier != adaptiveData.setTier) {
         this.maxEnergy = adaptiveData.maxEnergy;
         this.amps = adaptiveData.amps;
         this.voltage = adaptiveData.voltage;
         this.setTier = adaptiveData.setTier;
         if (this.io == IO.OUT) {
            this.energyContainer.resetBasicInfo(this.maxEnergy, 0L, 0L, this.voltage, this.amps);
         } else {
            this.energyContainer.resetBasicInfo(this.maxEnergy, this.voltage, this.amps, 0L, 0L);
         }

         this.updateMultiMachine();
      }

      if (this.isConnect) {
         ActiveAdaptiveNetStatistics.increment("energy", this.frequency, this.net_uuid, this.special, this.getBlockPos());
      }

      return flag;
   }

   @Override
   public boolean isEndpointRemoved() {
      return this.holder.getSelf().isRemoved();
   }

   public UUID getNet_uuid() {
      return this.net_uuid;
   }

   public String getName() {
      return this.name;
   }

   public void setName(final String name) {
      this.name = name;
   }

   @Override
   public long getFrequency() {
      return this.frequency;
   }
}
