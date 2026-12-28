package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;
import snownee.jade.JadeClient;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.Identifiers;
import snownee.jade.api.config.IWailaConfig;

import static com.dishanhai.gt_shanhai.integration.jade.provider.HatchJadeData.ID;

/** Compose after the special machine panels and before the knowledge hint. Keep the host's name and icon. */
public final class HatchJadeProvider {
    private static final ResourceLocation STELLAR = new ResourceLocation("gt_shanhai", "stellar_jade");
    private static final ResourceLocation BUFFER = new ResourceLocation("gtceu", "me_pattern_buffer");
    private static final ResourceLocation PROXY = new ResourceLocation("gtceu", "me_pattern_buffer_proxy");

    private HatchJadeProvider() {}

    public static void register(IWailaClientRegistration reg) {
        reg.addConfig(ID, true);
        reg.addTooltipCollectedCallback(105, (tooltip, accessor) -> {
            if (accessor instanceof BlockAccessor block) collect(tooltip, block);
        });
        reg.addBeforeRenderCallback(104, (tooltip, area, g, accessor, colors) -> {
            var panels = tooltip.get(ID);
            if (panels.size() != 1 || !(panels.getFirst() instanceof HatchJadePanel panel)) return false;
            if (staleFrame(panel.accessor, accessor)) return true;
            return JadePanelSurface.draw(tooltip, area, g, colors, panel.theme);
        });
    }

    // Jade keeps the last renderer while waiting for the next target's first reply. A null accessor is its fade-out.
    static boolean staleFrame(BlockAccessor collected, @Nullable Accessor<?> current) {
        return current != null && current != collected;
    }

    private static void collect(ITooltip tooltip, BlockAccessor block) {
        if (block.isFakeBlock() || block.getHitResult().getType() != HitResult.Type.BLOCK
                || !(block.getBlockEntity() instanceof MetaMachineBlockEntity holder)
                || holder.isRemoved() || holder.getMetaMachine() == null) return;
        var definition = holder.getMetaMachine().getDefinition();
        var id = definition.getId();
        var guide = HatchGuide.find(id);
        if (guide == null || block.getBlock() != definition.getBlock() || !tooltip.get(STELLAR).isEmpty()
                || !tooltip.get(MillenniumJadeData.ID).isEmpty()) return;
        var level = Minecraft.getInstance().level;
        if (level == null || block.getLevel() != level || holder.getLevel() != level
                || !holder.getBlockPos().equals(block.getPosition()) || !level.isLoaded(block.getPosition())
                || level.getBlockState(block.getPosition()) != block.getBlockState()) return;
        var config = IWailaConfig.get();
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        if (!options.themed() || !config.getPlugin().get(ID)
                || config.getGeneral().getDisplayMode() == IWailaConfig.DisplayMode.LITE && !block.showDetails()) return;
        boolean details = block.showDetails() || !options.compactJade() || JadeClient.showDetails.isUnbound();
        var root = block.getServerData();
        var dimension = level.dimension().location().toString();
        var part = HatchJadeData.read(root, dimension, id, block.getPosition());
        if (part == null) discardStaleSource(tooltip, root, dimension, id, block.getPosition());
        var source = Source.forKind(guide.kind());
        var readings = new HatchReadings();
        var payload = source == null ? null : source.visible(tooltip, root);
        boolean consumed = part != null && readings.append(guide, part, payload, details);
        // Older servers have no identity envelope. Never replace their working legacy provider with a guess.
        if (part == null && payload != null) return;
        if (details && consumed && payload != null) omitDuplicates(guide.kind(), tooltip, root, payload, readings);
        var panel = new HatchJadePanel(block, guide, part, readings, details);
        if (consumed && source != null) tooltip.remove(source.uid());
        tooltip.add(tooltip.get(Identifiers.CORE_OBJECT_NAME).isEmpty() ? 0 : 1, panel);
    }

    // Suppress only our extra row when a visible contributor already reports the very same value.
    static void omitDuplicates(HatchGuide.Kind kind, ITooltip tooltip, CompoundTag root, CompoundTag payload,
                               HatchReadings readings) {
        if (kind == HatchGuide.Kind.THREAD && !readings.booster().isEmpty()) {
            var stack = readings.booster();
            String name = stack.getHoverName().getString();
            String message = stack.getCount() + "× " + HatchReadings.plain(name);
            var storage = tooltip.get(Identifiers.UNIVERSAL_ITEM_STORAGE);
            if (storage.stream().anyMatch(line -> message.equals(HatchReadings.plain(line.getMessage())))) {
                readings.omit("booster");
            }
        } else if ((kind == HatchGuide.Kind.PATTERN || kind == HatchGuide.Kind.PROXY)
                && root.contains("proxies", Tag.TAG_INT) && payload.contains("proxyCount", Tag.TAG_INT)
                && root.getInt("proxies") == payload.getInt("proxyCount")) {
            var nativeLines = tooltip.get(kind == HatchGuide.Kind.PATTERN ? BUFFER : PROXY);
            String count = Component.translatable("gtceu.top.proxies_bound", root.getInt("proxies")).getString();
            if (nativeLines.stream().anyMatch(line -> count.equals(line.getMessage()))) readings.omit("proxies");
        }
    }

    // Jade verifies xyz only. A late packet can carry another hatch's rows at the same coordinates.
    // Select the contributor from that packet, never from the replacement block.
    static void discardStaleSource(ITooltip tooltip, CompoundTag root, String dimension, ResourceLocation id, BlockPos pos) {
        if (!root.contains(HatchJadeData.DATA, Tag.TAG_COMPOUND) || HatchJadeData.matches(root, dimension, id, pos)) return;
        var tag = root.getCompound(HatchJadeData.DATA);
        if (!tag.contains("dimension", Tag.TAG_STRING) || !tag.contains("pos", Tag.TAG_LONG)) return;
        var previous = HatchGuide.find(ResourceLocation.tryParse(tag.getString("id")));
        if (previous == null) return;
        var source = Source.forKind(previous.kind());
        if (source != null && !root.getCompound(source.key()).isEmpty()) tooltip.remove(source.uid());
    }

    /** Respect each contributor's existing switch. The AE provider also serves unrelated machines. */
    record Source(ResourceLocation uid, String key) {
        static @Nullable Source forKind(HatchGuide.Kind kind) {
            return switch (kind) {
                case THREAD -> new Source(RecipeThreadHatchInfoProvider.INSTANCE.getUid(), RecipeThreadHatchInfoProvider.getDataKey());
                case HUB -> new Source(HubInfoProvider.INSTANCE.getUid(), "hub");
                case PATTERN, PROXY -> new Source(RecipeTypePatternBufferInfoProvider.INSTANCE.getUid(), "recipeTypePatternBuffer");
                case SYNTHESIS -> new Source(SelfSynthesisChamberInfoProvider.INSTANCE.getUid(), "selfSynthesisChamber");
                case BUS, FLUID, DUAL, TAG, STOCK, DISK, PHASE, RAIL ->
                        new Source(DShanhaiAENetworkInfoProvider.INSTANCE.getUid(), "dShanhaiAeNetwork");
                default -> null;
            };
        }

        @Nullable CompoundTag visible(ITooltip tooltip, CompoundTag root) {
            return tooltip.get(uid).isEmpty() ? null : root.getCompound(key);
        }
    }
}
