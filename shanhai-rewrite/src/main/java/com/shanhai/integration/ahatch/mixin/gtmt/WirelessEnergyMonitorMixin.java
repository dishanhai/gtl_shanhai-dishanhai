// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.mixin.gtmt;

import com.glodblock.github.extendedae.client.render.EAEHighlightHandler;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IFancyUIMachine;
import com.gregtechceu.gtceu.client.util.TooltipHelper;
import com.hepdd.gtmthings.api.misc.WirelessEnergyManager;
import com.hepdd.gtmthings.common.block.machine.electric.WirelessEnergyMonitor;
import com.hepdd.gtmthings.utils.TeamUtil;
import com.lowdragmc.lowdraglib.LDLib;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.util.ClickData;
import com.lowdragmc.lowdraglib.gui.widget.ComponentPanelWidget;
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.mojang.datafixers.util.Pair;
import com.shanhai.integration.ahatch.api.util.SortedEntriesStorage;
import com.shanhai.integration.ahatch.api.util.VoltageLevelLookup;
import com.shanhai.integration.ahatch.integration.gtmt.newmonitor.EnergyStat;
import com.shanhai.integration.ahatch.integration.gtmt.newmonitor.FormatUtil;
import com.shanhai.integration.ahatch.util.AHUtil;
import com.shanhai.integration.ahatch.util.copy.MessageUtil;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.HoverEvent.Action;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({WirelessEnergyMonitor.class})
public abstract class WirelessEnergyMonitorMixin extends MetaMachine implements IFancyUIMachine {
   @Shadow(
      remap = false
   )
   private UUID userid;
   @Shadow(
      remap = false
   )
   private boolean all = false;
   @Unique
   private boolean gtmadvancedhatch$isScientificNotation = false;
   @Unique
   private int gtmadvancedhatch$netPower = 0;
   @Unique
   private Player gtmadvancedhatch$player;

   public WirelessEnergyMonitorMixin(IMachineBlockEntity holder) {
      super(holder);
   }

   @Shadow(
      remap = false
   )
   protected abstract void addDisplayText(@NotNull List<Component> textList);

   @Shadow(
      remap = false
   )
   private static Component getTimeToFillDrainText(BigInteger timeToFillSeconds) {
      return null;
   }

   @Shadow(
      remap = false
   )
   protected abstract List<Entry<Pair<UUID, MetaMachine>, Long>> getSortedEntries();

   @Shadow(
      remap = false
   )
   protected abstract void handleDisplayClick(String componentData, ClickData clickData);

   @Unique
   private ResourceKey<Level> gtmadvancedhatch$getDimensionKey(ResourceLocation resourceLocation) {
      return ResourceKey.create(Registries.DIMENSION, resourceLocation);
   }

   @Inject(
      remap = false,
      method = {"handleDisplayClick"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void handleDisplayClickMixin(String componentData, ClickData clickData, CallbackInfo ci) {
      if (!clickData.isRemote) {
         switch (componentData) {
            case "isScientificNotation":
               this.gtmadvancedhatch$isScientificNotation = !this.gtmadvancedhatch$isScientificNotation;
               break;
            case "netPower":
               this.gtmadvancedhatch$netPower++;
               if (this.gtmadvancedhatch$netPower > 2) {
                  this.gtmadvancedhatch$netPower = 0;
               }
               break;
            case "all":
               this.all = !this.all;
               break;
            case "reset":
               WirelessEnergyManager.setUserEU(this.userid, BigInteger.ZERO);
               break;
            default:
               String[] parts = componentData.split(", ");
               BlockPos pos = new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
               if (LDLib.isModLoaded("expatternprovider")) {
                  EAEHighlightHandler.highlight(pos, this.gtmadvancedhatch$getDimensionKey(new ResourceLocation(parts[3])), System.currentTimeMillis() + 15000L);
               }

               if (this.gtmadvancedhatch$player != null) {
                  Component message = MessageUtil.createEnhancedHighlightMessage(
                     this.gtmadvancedhatch$player,
                     pos,
                     this.gtmadvancedhatch$player.level().dimension(),
                     Component.translatable(parts[4]),
                     "gtmthings.machine.highlight"
                  );
                  this.gtmadvancedhatch$player.displayClientMessage(message, false);
               }
         }
      }

      ci.cancel();
   }

   @Inject(
      remap = false,
      method = {"createUIWidget"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void createUIWidgetMixin(CallbackInfoReturnable<Widget> cir) {
      WidgetGroup group = new WidgetGroup(0, 0, 236, 125);
      group.addWidget(
         new DraggableScrollableWidgetGroup(4, 4, 228, 117)
            .setBackground(GuiTextures.DISPLAY)
            .addWidget(new LabelWidget(4, 5, this.self().getBlockState().getBlock().getDescriptionId()))
            .addWidget((new ComponentPanelWidget(4, 17, this::addDisplayText) {
               public void readUpdateInfo(int id, FriendlyByteBuf buffer) {
                  this.lastText.clear();
                  int count = buffer.readVarInt();

                  for (int i = 0; i < count; i++) {
                     this.lastText.add(buffer.readComponent());
                  }

                  this.lastText = FormatUtil.getLastText(this.lastText);
                  this.formatDisplayText();
                  this.updateComponentTextSize();
               }
            }).setMaxWidthLimit(220).clickHandler(this::handleDisplayClick))
      );
      group.setBackground(new IGuiTexture[]{GuiTextures.BACKGROUND_INVERSE});
      cir.setReturnValue(group);
      cir.cancel();
   }

   @Inject(
      method = {"shouldOpenUI"},
      remap = false,
      at = {@At("HEAD")}
   )
   private void shouldOpenUIMixin(Player player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<Boolean> cir) {
      this.gtmadvancedhatch$player = player;
   }

   @Inject(
      remap = false,
      method = {"addDisplayText"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void addDisplayTextMixin(@NotNull List<Component> textList, CallbackInfo ci) {
      BigInteger energyTotal = WirelessEnergyManager.getUserEU(this.userid);
      String energyTotalString = FormatUtil.formatBigDecimalNumberOrSicWithSign(new BigDecimal(energyTotal), this.gtmadvancedhatch$isScientificNotation);
      Component name = AHUtil.getTeamName(this.holder.level(), this.userid);
      textList.add(Component.translatable("gtmthings.machine.wireless_energy_monitor.tooltip.0", new Object[]{name}).withStyle(ChatFormatting.AQUA));
      textList.add(Component.literal("formatWidth,gtmthings.machine.wireless_energy_monitor.tooltip.1,200,GOLD"));
      textList.add(Component.literal(energyTotalString.charAt(0) == '+' ? energyTotalString.substring(1) : energyTotalString));
      EnergyStat stat = EnergyStat.createOrgetEnergyStat(this.userid);
      textList.add(Component.translatable("gtmthings.machine.wireless_energy_monitor.tooltip.net_power"));
      BigDecimal avgMinute = stat.getMinuteAvg();
      textList.add(Component.literal("formatWidth,gtmthings.machine.wireless_energy_monitor.tooltip.last_minute,200,AQUA"));
      textList.add(Component.literal(FormatUtil.formatBigDecimalNumberOrSicWithSign(avgMinute, this.gtmadvancedhatch$isScientificNotation)));
      BigDecimal avgHour = stat.getHourAvg();
      textList.add(Component.literal("formatWidth,gtmthings.machine.wireless_energy_monitor.tooltip.last_hour,200,YELLOW"));
      textList.add(Component.literal(FormatUtil.formatBigDecimalNumberOrSicWithSign(avgHour, this.gtmadvancedhatch$isScientificNotation)));
      BigDecimal avgDay = stat.getDayAvg();
      textList.add(Component.literal("formatWidth,gtmthings.machine.wireless_energy_monitor.tooltip.last_day,200,GREEN"));
      textList.add(Component.literal(FormatUtil.formatBigDecimalNumberOrSicWithSign(avgDay, this.gtmadvancedhatch$isScientificNotation)));
      BigDecimal avgEnergy = stat.getAvgEnergy();
      textList.add(Component.literal("formatWidth,gtmthings.machine.wireless_energy_monitor.tooltip.now,200,LIGHT_PURPLE"));
      textList.add(Component.literal(FormatUtil.formatBigDecimalNumberOrSicWithSign(avgEnergy, this.gtmadvancedhatch$isScientificNotation)));
      textList.add(
         Component.translatable("gtmthings.machine.wireless_energy_monitor.tooltip.statistics")
            .append(
               ComponentPanelWidget.withButton(
                  this.all
                     ? Component.translatable("gtmthings.machine.wireless_energy_monitor.tooltip.all")
                     : Component.translatable("gtmthings.machine.wireless_energy_monitor.tooltip.team"),
                  "all"
               )
            )
            .append(Component.literal(" "))
            .append(
               Component.translatable("gtmthings.machine.wireless_energy_monitor.tooltip.format")
                  .append(
                     ComponentPanelWidget.withButton(
                        this.gtmadvancedhatch$isScientificNotation
                           ? Component.translatable("gtmthings.machine.wireless_energy_monitor.tooltip.scientific_notation")
                           : Component.translatable("gtmthings.machine.wireless_energy_monitor.tooltip.unit"),
                        "isScientificNotation",
                        Objects.requireNonNull(ChatFormatting.AQUA.getColor())
                     )
                  )
            )
            .append(Component.literal(" "))
            .append(
               Component.translatable("gtmthings.machine.wireless_energy_monitor.tooltip.netPower")
                  .append(
                     ComponentPanelWidget.withButton(
                        this.gtmadvancedhatch$netPower == 0
                           ? Component.translatable("gtmthings.machine.wireless_energy_monitor.net_power_all")
                           : (
                              this.gtmadvancedhatch$netPower == 1
                                 ? Component.translatable("gtmthings.machine.wireless_energy_monitor.net_power_positive")
                                 : Component.translatable("gtmthings.machine.wireless_energy_monitor.net_power_negative")
                           ),
                        "netPower",
                        Objects.requireNonNull(ChatFormatting.LIGHT_PURPLE.getColor())
                     )
                  )
            )
      );
      int compare = avgEnergy.compareTo(BigDecimal.valueOf(0L));
      if (compare > 0) {
         textList.add(
            Component.translatable(
                  "gtceu.multiblock.power_substation.time_to_fill",
                  new Object[]{Component.translatable("gtmthings.machine.wireless_energy_monitor.tooltip.time_to_fill")}
               )
               .append(Component.literal(" "))
               .append(
                  ComponentPanelWidget.withButton(
                     Component.literal("\u6e05\u7a7a\u7535\u7f51"), "reset", Objects.requireNonNull(ChatFormatting.DARK_RED.getColor())
                  )
               )
               .withStyle(ChatFormatting.GRAY)
         );
      } else if (compare < 0) {
         textList.add(
            Component.translatable(
                  "gtceu.multiblock.power_substation.time_to_drain",
                  new Object[]{getTimeToFillDrainText(energyTotal.divide(avgEnergy.abs().toBigInteger().multiply(BigInteger.valueOf(20L))))}
               )
               .withStyle(ChatFormatting.GRAY)
         );
      }

      for (Entry<Pair<UUID, MetaMachine>, BigDecimal> m : SortedEntriesStorage.getSortedEntries(this.getOffsetTimer())) {
         if (m.getKey() != null) {
            UUID uuid = (UUID)m.getKey().getFirst();
            if (this.all || TeamUtil.getTeamUUID(uuid) == TeamUtil.getTeamUUID(this.userid)) {
               MetaMachine machine = (MetaMachine)m.getKey().getSecond();
               BigDecimal eut = m.getValue();
               String pos = machine.getPos().toShortString();
               Level level = machine.getLevel();
               if (level != null) {
                  String machineName = machine.getBlockState().getBlock().getDescriptionId();
                  MutableComponent component = Component.translatable(machineName)
                     .withStyle(
                        Style.EMPTY
                           .withHoverEvent(
                              new HoverEvent(
                                 Action.SHOW_TEXT,
                                 Component.translatable(
                                       "recipe.condition.dimension.tooltip", new Object[]{Objects.requireNonNull(machine.getLevel()).dimension().location()}
                                    )
                                    .append(" [")
                                    .append(pos)
                                    .append("] ")
                                    .append(
                                       Component.translatable(
                                          "gtmthings.machine.wireless_energy_monitor.tooltip.0", new Object[]{AHUtil.GetName(this.holder.level(), uuid)}
                                       )
                                    )
                              )
                           )
                     )
                     .append(" ");
                  if (eut.compareTo(BigDecimal.ZERO) > 0) {
                     component.append(
                           Component.literal(FormatUtil.formatBigDecimalNumberOrSicWithSign(eut, this.gtmadvancedhatch$isScientificNotation))
                              .withStyle(ChatFormatting.GREEN)
                        )
                        .append(" EU/t (");
                  } else {
                     component.append(
                           Component.literal(FormatUtil.formatBigDecimalNumberOrSicWithSign(eut, this.gtmadvancedhatch$isScientificNotation))
                              .withStyle(ChatFormatting.RED)
                        )
                        .append(" EU/t (");
                  }

                  component.append(
                        ComponentPanelWidget.withButton(
                           Component.literal(VoltageLevelLookup.findVoltageLevel(eut.abs())), pos + ", " + level.dimension().location() + ", " + machineName
                        )
                     )
                     .append(")");
                  if (this.gtmadvancedhatch$netPower == 1 && eut.compareTo(BigDecimal.ZERO) > 0) {
                     textList.add(component);
                  } else if (this.gtmadvancedhatch$netPower == 2 && eut.compareTo(BigDecimal.ZERO) < 0) {
                     textList.add(component);
                  } else if (this.gtmadvancedhatch$netPower == 0) {
                     textList.add(component);
                  }
               }
            }
         }
      }

      ci.cancel();
   }

   public void onAddFancyInformationTooltip(@NotNull List<Component> tooltips) {
      super.onAddFancyInformationTooltip(tooltips);
      tooltips.add(
         Component.literal("\u683c\u5f0f\u5316\u8bcd\u5934\u5bf9\u5e94\u91cf\u7ea7")
            .withStyle(style -> style.withColor(TooltipHelper.RAINBOW_SLOW.getCurrent()))
      );
      tooltips.add(Component.literal("T(\u592a)----1E12").withStyle(ChatFormatting.GOLD));
      tooltips.add(Component.literal("P(\u62cd)----1E15").withStyle(ChatFormatting.RED));
      tooltips.add(Component.literal("E(\u827e)----1E18").withStyle(ChatFormatting.YELLOW));
      tooltips.add(Component.literal("Z(\u6cfd)----1E21").withStyle(ChatFormatting.GREEN));
      tooltips.add(Component.literal("Y(\u5c27)----1E24").withStyle(ChatFormatting.AQUA));
      tooltips.add(Component.literal("R(\u5bb9)----1E27").withStyle(ChatFormatting.LIGHT_PURPLE));
      tooltips.add(Component.literal("Q(\u6606)----1E30").withStyle(ChatFormatting.DARK_AQUA));
   }
}
