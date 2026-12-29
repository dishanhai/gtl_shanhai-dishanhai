package com.dishanhai.gt_shanhai.common.item;

import com.dishanhai.gt_shanhai.common.culture.CultureEvents;
import com.dishanhai.gt_shanhai.common.personnel.PersonnelService;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineLink;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine;
import com.dishanhai.gt_shanhai.common.machine.starlifter.EngineeringRecognition;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.Map;

/**
 * 归墟超维度链接模块：右键已成型归墟视界枢核记录，再右键原始终焉引擎完成绑定。
 * 绑定后归墟接管该引擎的模组（允许跨维度、不限距离，目标区块需已加载）。
 * 一台归墟最多绑一台引擎；生存模式绑定成功消耗物品，创造模式只清除记录。
 * 潜行右键归墟主机 = 解除它的绑定；潜行右键其他方块 = 清除物品上的记录。
 */
public class GuixuHyperdimensionalLinkModuleItem extends Item {

    private static final String KEY_ROOT = "sh_guixu_link_source";
    private static final String KEY_DIMENSION = "dimension";
    private static final String KEY_X = "x";
    private static final String KEY_Y = "y";
    private static final String KEY_Z = "z";

    public GuixuHyperdimensionalLinkModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return handleBlockUse(context.getLevel(), context.getPlayer(), context.getItemInHand(), context.getClickedPos());
    }

    public InteractionResult handleBlockUse(Level level, Player player, ItemStack stack, BlockPos clickedPos) {
        if (player == null) {
            return InteractionResult.PASS;
        }
        MetaMachine machine = getMachine(level, clickedPos);

        if (player.isShiftKeyDown()) {
            if (machine instanceof GuixuVisionCoreMachine guixu && guixu.hasEngineLink()) {
                if (!level.isClientSide) {
                    if (!GuixuLinkAccess.mayEdit(player, guixu)) return InteractionResult.CONSUME;
                    guixu.unlinkEngine();
                    if (!guixu.hasEngineLink() && player instanceof ServerPlayer employee) {
                        CultureEvents.emit(employee, "guixu_operation", "link_removed", clickedPos, Map.of("link", "engine"));
                    }
                }
                send(player, level, ChatFormatting.YELLOW, "unlinked");
            } else {
                if (!level.isClientSide) clearBinding(stack);
                send(player, level, ChatFormatting.YELLOW, "cleared");
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (machine instanceof GuixuVisionCoreMachine guixu) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (!GuixuLinkAccess.mayEdit(player, guixu)) return InteractionResult.CONSUME;
            if (!guixu.isFormed()) {
                send(player, level, ChatFormatting.RED, "host_unformed");
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            storeBinding(stack, level, guixu);
            send(player, level, ChatFormatting.GREEN, "recorded", guixu.getPos().toShortString());
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (machine instanceof PrimordialOmegaEngineMachine engine) {
            if (!GuixuEngineLink.isLinkableEngine(engine)) {
                return InteractionResult.PASS;
            }
            return bindEngine(level, player, stack, engine);
        }

        return InteractionResult.PASS;
    }

    private InteractionResult bindEngine(Level level, Player player, ItemStack stack, PrimordialOmegaEngineMachine engine) {
        InteractionResult result = InteractionResult.sidedSuccess(level.isClientSide);
        if (!engine.isFormed()) {
            send(player, level, ChatFormatting.RED, "engine_unformed");
            return result;
        }
        CompoundTag binding = getBinding(stack);
        if (binding == null) {
            send(player, level, ChatFormatting.RED, "host_required");
            return result;
        }
        // 客户端没有其他维度的世界：校验与绑定都只在服务端做，客户端只负责吞掉这次点击
        if (level.isClientSide || level.getServer() == null) {
            return result;
        }
        BlockPos hostPos = new BlockPos(binding.getInt(KEY_X), binding.getInt(KEY_Y), binding.getInt(KEY_Z));
        ResourceLocation hostDim = ResourceLocation.tryParse(binding.getString(KEY_DIMENSION));
        ServerLevel hostLevel = hostDim == null ? null
                : level.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, hostDim));
        if (hostLevel != null && !hostLevel.hasChunkAt(hostPos)) {
            send(player, level, ChatFormatting.RED, "host_unloaded");
            return result;
        }
        if (hostLevel == null || !(getMachine(hostLevel, hostPos) instanceof GuixuVisionCoreMachine guixu)
                || !guixu.isFormed()) {
            send(player, level, ChatFormatting.RED, "host_unavailable");
            return result;
        }
        if (!GuixuLinkAccess.mayEdit(player, guixu) || !GuixuLinkAccess.mayEdit(player, engine)) return result;
        if (!GuixuLinkAccess.matches(binding, guixu.guixuInstanceId())) {
            clearBinding(stack);
            send(player, level, ChatFormatting.RED, "host_required");
            return result;
        }
        if (guixu.isLinkedToEngine(engine)) {
            send(player, level, ChatFormatting.YELLOW, "already_linked");
            return result;
        }
        if (guixu.hasEngineLink()) {
            send(player, level, ChatFormatting.RED, "host_occupied");
            return result;
        }
        if (guixu.isEngineClaimedByOther(engine)) {
            send(player, level, ChatFormatting.RED, "engine_claimed");
            return result;
        }
        guixu.linkEngine(engine);
        if (!guixu.isLinkedToEngine(engine)) return result;
        if (player.getAbilities().instabuild) {
            clearBinding(stack);
        } else {
            stack.shrink(1);
        }
        send(player, level, ChatFormatting.GREEN, "linked", engine.getPos().toShortString());
        player.sendSystemMessage(EngineeringRecognition.inline(EngineeringRecognition.Event.GUIXU_LINK));
        if (player instanceof ServerPlayer employee) {
            PersonnelService.recordMilestone(employee, "guixu_engine_linked");
            CultureEvents.emit(employee, "guixu_operation", "engine_linked", engine.getPos(), Map.of());
        }
        return result;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag binding = getBinding(stack);
        if (binding != null) {
            tooltip.add(GuixuArchiveReadouts.text("address", binding.getString(KEY_DIMENSION),
                    binding.getInt(KEY_X), binding.getInt(KEY_Y), binding.getInt(KEY_Z)).copy()
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    private static MetaMachine getMachine(Level level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof IMachineBlockEntity machineBlockEntity)) {
            return null;
        }
        return machineBlockEntity.getMetaMachine();
    }

    private static void storeBinding(ItemStack stack, Level level, GuixuVisionCoreMachine host) {
        BlockPos pos = host.getPos();
        CompoundTag root = new CompoundTag();
        GuixuLinkAccess.record(root, host.guixuInstanceId());
        root.putString(KEY_DIMENSION, GuixuEngineLink.dimensionOf(level));
        root.putInt(KEY_X, pos.getX());
        root.putInt(KEY_Y, pos.getY());
        root.putInt(KEY_Z, pos.getZ());
        stack.getOrCreateTag().put(KEY_ROOT, root);
    }

    private static CompoundTag getBinding(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(KEY_ROOT)) {
            return null;
        }
        CompoundTag root = tag.getCompound(KEY_ROOT);
        if (!root.contains(KEY_DIMENSION, net.minecraft.nbt.Tag.TAG_STRING)
                || !root.contains(KEY_X, net.minecraft.nbt.Tag.TAG_INT) || !root.contains(KEY_Y, net.minecraft.nbt.Tag.TAG_INT)
                || !root.contains(KEY_Z, net.minecraft.nbt.Tag.TAG_INT)) {
            return null;
        }
        return root;
    }

    private static void clearBinding(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag != null) {
            tag.remove(KEY_ROOT);
        }
    }

    private static void send(Player player, Level level, ChatFormatting color, String key, Object... args) {
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable("gt_shanhai.guixu.link." + key, args).withStyle(color), true);
        }
    }
}
