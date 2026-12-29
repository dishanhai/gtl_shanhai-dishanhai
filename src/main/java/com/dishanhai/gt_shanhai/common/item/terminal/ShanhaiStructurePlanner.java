package com.dishanhai.gt_shanhai.common.item.terminal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.IntFunction;

import com.dishanhai.gt_shanhai.common.item.ShanhaiUltimateTerminalConfig;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerPattern;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalOrientation;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftBlocks;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftHatches;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.predicates.SimplePredicate;
import com.lowdragmc.lowdraglib.utils.BlockInfo;

import net.minecraft.commands.CommandRuntimeException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.Lazy;
import net.minecraftforge.registries.ForgeRegistries;
import org.gtlcore.gtlcore.common.block.BlockMap;

public final class ShanhaiStructurePlanner {

    @FunctionalInterface
    public interface CandidatePriority {
        int priority(ItemStack candidate);
    }

    private record Candidate(ItemStack item, BlockState state) {
        private Candidate {
            item = item == null ? ItemStack.EMPTY : item.copyWithCount(1);
            state = state == null ? Blocks.AIR.defaultBlockState() : state;
        }
    }

    private ShanhaiStructurePlanner() {}

    public static ShanhaiStructurePlan scan(IMultiController controller, ItemStack terminal) {
        return scan(controller, terminal, candidate -> Integer.MAX_VALUE);
    }

    public static ShanhaiStructurePlan scan(IMultiController controller, ItemStack terminal,
                                            CandidatePriority priority) {
        if (controller instanceof HelioliftControllerMachine machine) return scanHeliolift(machine, null);
        Level level = controller.self().getLevel();
        var orientation = controller instanceof OrbitalControllerMachine orbital ? orbital.archiveOrientation() : null;
        boolean mirrored = orientation == null && ShanhaiUltimateTerminalConfig.isMirrored(terminal);
        boolean noChambers = ShanhaiUltimateTerminalConfig.isNoChamberMode(terminal);
        int repeatCount = orientation != null ? 1 : ShanhaiUltimateTerminalConfig.getRepeatCount(terminal);
        List<ShanhaiStructurePlan.Entry> entries = new ArrayList<>();
        CandidateCache candidateCache = new CandidateCache();
        for (ShanhaiStructurePatternAdapter.Slot slot
                : ShanhaiStructurePatternAdapter.map(controller, repeatCount, mirrored)) {
            if (slot.pos().equals(controller.self().getPos())) continue;
            entries.add(classify(level, slot.pos(), slot.predicate(), terminal, priority, candidateCache,
                    orientation));
        }
        List<ShanhaiStructurePlan.Entry> normalized = new ArrayList<>(entries.size());
        for (ShanhaiStructurePlan.Entry entry : entries) {
            if (!noChambers && entry.chamberCapable()) {
                normalized.add(new ShanhaiStructurePlan.Entry(entry.pos(),
                        ShanhaiStructurePlan.Kind.CHAMBER_HINT, entry.desired(), entry.desiredState(),
                        entry.current(), entry.currentState(),
                        entry.candidates(), true, entry.currentMatchesStructure()));
            } else if (entry.chamberCapable()
                    && entry.kind() == ShanhaiStructurePlan.Kind.SATISFIED) {
                normalized.add(new ShanhaiStructurePlan.Entry(entry.pos(),
                        ShanhaiStructurePlan.Kind.CHAMBER_HINT, entry.desired(), entry.desiredState(),
                        entry.current(), entry.currentState(),
                        entry.candidates(), true, entry.currentMatchesStructure()));
            } else {
                normalized.add(entry);
            }
        }
        Block controllerBlock = controller.self().getBlockState().getBlock();
        var machineId = ForgeRegistries.BLOCKS.getKey(controllerBlock);
        return new ShanhaiStructurePlan(
                GlobalPos.of(level.dimension(), controller.self().getPos()),
                machineId == null ? "" : machineId.toString(), mirrored, repeatCount, normalized);
    }

    /** A non-null snapshot comes from the batched builder's successful site checks, before ordering. */
    public static ShanhaiStructurePlan scanHeliolift(HelioliftControllerMachine machine, BitSet existing) {
        var level = (ServerLevel) machine.getLevel();
        var layout = machine.constructionLayout();
        var entries = helioliftEntries(layout, machine.getPos(), existing,
                (pos, reason) -> readHeliolift(level, pos, reason), index -> HelioliftBlocks.state(layout, index),
                List.of(HelioliftHatches.blocks(layout.universal())));
        return new ShanhaiStructurePlan(GlobalPos.of(level.dimension(), machine.getPos()),
                machine.getDefinition().getId().toString(), false, 1, entries);
    }

    static List<ShanhaiStructurePlan.Entry> helioliftEntries(HelioliftLayout layout, BlockPos host, BitSet existing,
                                                            BiFunction<BlockPos, String, BlockState> read,
                                                            IntFunction<BlockState> expectedState,
                                                            List<Block> hatches) {
        var center = host.subtract(layout.controller());
        var entries = new ArrayList<ShanhaiStructurePlan.Entry>();
        var materials = new IdentityHashMap<Block, ItemStack>();
        requireClear(center, layout.walkway(), read, "gt_shanhai.heliolift.command.reason.walkway");
        for (var beam : layout.beams()) {
            requireClear(center, beam.path(), read, "gt_shanhai.heliolift.command.reason.path");
        }
        requireClear(center, HelioliftConstruction.reservedBays(layout), read, "gt_shanhai.heliolift.command.reason.occupied");
        // Show the local wall and deck before the report's line limit. Orders retain the builder's indices.
        int count = layout.buildSize();
        int first = existing == null ? layout.size() : 0;
        for (int offset = 0; offset < count; offset++) {
            int i = (first + offset) % count;
            var pos = center.offset(layout.x(i), layout.y(i), layout.z(i));
            var current = read.apply(pos, "gt_shanhai.heliolift.command.reason.occupied");
            var expected = expectedState.apply(i);
            boolean socket = layout.hatch(i);
            boolean installed = socket && hatches.contains(current.getBlock());
            boolean matched = current == expected || installed;
            if (matched && (!socket || existing != null)) continue;
            // The normal lens at the pole is promoted in place after structural verification.
            if (i == layout.anchorIndex() && current == expected.getBlock().defaultBlockState()) continue;
            var kind = matched ? ShanhaiStructurePlan.Kind.CHAMBER_HINT
                    : current.isAir() ? ShanhaiStructurePlan.Kind.PLACE : ShanhaiStructurePlan.Kind.BLOCKED;
            if (existing != null && (existing.get(i) || kind == ShanhaiStructurePlan.Kind.BLOCKED)) {
                throw new CommandRuntimeException(Component.translatable("gt_shanhai.heliolift.command.reason.changed")
                        .append(" ").append(pos.toShortString()));
            }
            var wanted = materials.computeIfAbsent(expected.getBlock(), ItemStack::new);
            List<ItemStack> candidates = existing == null ? List.of(wanted) : List.of();
            if (socket && existing == null) {
                candidates = new ArrayList<>(candidates);
                for (var block : hatches) candidates.add(materials.computeIfAbsent(block, ItemStack::new));
            }
            entries.add(new ShanhaiStructurePlan.Entry(pos, kind, wanted, expected,
                    matched ? materials.computeIfAbsent(current.getBlock(), ItemStack::new) : ItemStack.EMPTY, current,
                    candidates, socket, matched));
        }
        return entries;
    }

    private static void requireClear(BlockPos center, List<BlockPos> offsets,
                                     BiFunction<BlockPos, String, BlockState> read, String reason) {
        for (var offset : offsets) {
            var pos = center.offset(offset);
            var state = read.apply(pos, reason);
            if (!state.isAir() || !state.getFluidState().isEmpty())
                throw new CommandRuntimeException(Component.translatable(reason).append(" ").append(pos.toShortString()));
        }
    }

    private static BlockState readHeliolift(ServerLevel level, BlockPos pos, String obstruction) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null)
            throw new CommandRuntimeException(Component.translatable("gt_shanhai.heliolift.command.reason.unloaded")
                    .append(" ").append(pos.toShortString()));
        var state = chunk.getBlockState(pos);
        if (state.isAir() && (!(state.is(Blocks.AIR) || state.is(Blocks.CAVE_AIR) || state.is(Blocks.VOID_AIR))
                || !state.getFluidState().isEmpty() || chunk.getBlockEntities().containsKey(pos)
                || chunk.getBlockEntityNbt(pos) != null))
            throw new CommandRuntimeException(Component.translatable(obstruction)
                    .append(" ").append(pos.toShortString()));
        return state;
    }

    private static ShanhaiStructurePlan.Entry classify(Level level, BlockPos pos,
                                                         TraceabilityPredicate predicate,
                                                         ItemStack terminal,
                                                         CandidatePriority priority,
                                                         CandidateCache candidateCache,
                                                         OrbitalOrientation orientation) {
        List<Candidate> allCandidates = collectCandidates(predicate, candidateCache);
        List<ItemStack> candidateItems = allCandidates.stream()
                .map(Candidate::item)
                .filter(stack -> !stack.isEmpty())
                .toList();
        boolean chamberCapable = allCandidates.stream()
                .map(candidate -> candidate.state().getBlock())
                .anyMatch(ShanhaiChamberClassifier::isChamberBlock);
        List<Candidate> ordinaryCandidates = allCandidates.stream()
                .filter(candidate -> !ShanhaiChamberClassifier.isChamberBlock(candidate.state().getBlock()))
                .filter(candidate -> candidate.state().getBlock() != Blocks.AIR)
                .sorted(Comparator.comparingInt(candidate -> priority.priority(candidate.item())))
                .toList();

        BlockState currentState = level.getBlockState(pos);
        ItemStack current = currentState.isAir()
                ? ItemStack.EMPTY : currentState.getBlock().asItem().getDefaultInstance();
        Block[] replacementFamily = replacementFamily(terminal);
        Block replacementTarget = replacementTarget(terminal, replacementFamily);
        boolean replacementApplies = replacementTarget != null && ordinaryCandidates.stream()
                .map(candidate -> candidate.state().getBlock())
                .anyMatch(block -> contains(replacementFamily, block));

        Candidate desiredCandidate = replacementApplies
                ? new Candidate(replacementTarget.asItem().getDefaultInstance(), replacementTarget.defaultBlockState())
                : ordinaryCandidates.stream().findFirst()
                        .orElse(new Candidate(ItemStack.EMPTY, Blocks.AIR.defaultBlockState()));
        ItemStack desired = desiredCandidate.item();
        BlockState desiredState = orientation == null ? desiredCandidate.state() : desiredCandidate.state().rotate(orientation.rotation());
        boolean hasBuildTarget = !desired.isEmpty()
                || desiredState.getBlock() instanceof LiquidBlock;
        Block currentBlock = currentState.getBlock();
        boolean currentAllowed = orientation != null ? OrbitalControllerPattern.matchesBlock(predicate, currentState, orientation)
                : matchesCurrentBlock(predicate.hasAir(), currentState.isAir(), allCandidates.stream()
                .map(candidate -> candidate.state().getBlock())
                .anyMatch(block -> block == currentBlock)
                && (!(currentBlock instanceof LiquidBlock) || currentState.getFluidState().isSource()));
        boolean currentMatchesStructure = currentAllowed
                || (replacementApplies && contains(replacementFamily, currentBlock));
        boolean fillingFlow = currentBlock instanceof LiquidBlock
                && currentBlock == desiredState.getBlock() && !currentState.getFluidState().isSource();

        ShanhaiStructurePlan.Kind kind;
        if (replacementApplies && contains(replacementFamily, currentBlock)
                && currentBlock != replacementTarget) {
            kind = ShanhaiStructurePlan.Kind.REPLACE;
        } else if (currentAllowed) {
            kind = ShanhaiStructurePlan.Kind.SATISFIED;
        } else if (currentState.isAir() || fillingFlow) {
            kind = hasBuildTarget ? ShanhaiStructurePlan.Kind.PLACE : ShanhaiStructurePlan.Kind.MANUAL;
        } else {
            kind = ShanhaiUltimateTerminalConfig.isAbsoluteReplaceMode(terminal) && hasBuildTarget
                    ? ShanhaiStructurePlan.Kind.FORCE_REPLACE
                    : ShanhaiStructurePlan.Kind.BLOCKED;
        }
        return new ShanhaiStructurePlan.Entry(pos, kind, desired, desiredState,
                current, currentState, candidateItems, chamberCapable, currentMatchesStructure);
    }

    /** 空氣謂詞沒有可放置候選，仍須直接判定已留空的位置為符合結構。 */
    static boolean matchesCurrentBlock(boolean allowsAir, boolean currentIsAir, boolean candidateMatches) {
        return (allowsAir && currentIsAir) || candidateMatches;
    }

    private static List<Candidate> collectCandidates(TraceabilityPredicate predicate, CandidateCache candidateCache) {
        List<Candidate> result = new ArrayList<>();
        addCandidates(result, predicate.limited, candidateCache);
        addCandidates(result, predicate.common, candidateCache);
        return new ArrayList<>(result);
    }

    private static void addCandidates(List<Candidate> result, List<SimplePredicate> predicates,
                                      CandidateCache candidateCache) {
        for (SimplePredicate simple : predicates) {
            result.addAll(candidateCache.get(simple));
        }
    }

    private static List<Candidate> readCandidates(SimplePredicate simple) {
        if (simple.candidates == null) return Collections.emptyList();
        BlockInfo[] infos = simple.candidates.get();
        if (infos == null || infos.length == 0) return Collections.emptyList();
        List<Candidate> result = new ArrayList<>(infos.length);
        for (BlockInfo info : infos) {
            BlockState state = info.getBlockState();
            ItemStack stack = itemStackFor(info, state);
            if (stack.isEmpty() && state.getBlock() == Blocks.AIR) continue;
            result.add(new Candidate(stack, state));
        }
        return Collections.unmodifiableList(result);
    }

    private static ItemStack itemStackFor(BlockInfo info, BlockState state) {
        if (state != null && state.getBlock() instanceof LiquidBlock liquidBlock) {
            return liquidBlock.getFluid().getBucket().getDefaultInstance();
        }
        ItemStack stack = info.getItemStackForm();
        return stack == null ? ItemStack.EMPTY : stack.copyWithCount(1);
    }

    private static final class CandidateCache {
        private final Map<SimplePredicate, List<Candidate>> byPredicate = new IdentityHashMap<>();

        private List<Candidate> get(SimplePredicate simple) {
            return byPredicate.computeIfAbsent(simple, ShanhaiStructurePlanner::readCandidates);
        }
    }

    private static Block[] replacementFamily(ItemStack terminal) {
        if (!ShanhaiUltimateTerminalConfig.isReplaceMode(terminal)) return new Block[0];
        String family = ShanhaiUltimateTerminalConfig.getReplacementFamily(terminal);
        Lazy<Block[]> lazy = BlockMap.tierBlockMap.get(family);
        return lazy == null ? new Block[0] : lazy.get();
    }

    private static Block replacementTarget(ItemStack terminal, Block[] family) {
        if (family.length == 0) return null;
        String familyName = ShanhaiUltimateTerminalConfig.getReplacementFamily(terminal);
        int tier = Math.min(ShanhaiUltimateTerminalConfig.getReplacementTier(terminal, familyName),
                family.length - 1);
        return family[tier];
    }

    private static boolean contains(Block[] blocks, Block block) {
        return Arrays.asList(blocks).contains(block);
    }

}
