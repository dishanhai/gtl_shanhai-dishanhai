package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.structure.GTStructure;
import com.dishanhai.gt_shanhai.api.structure.GTStructureResources;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockShapeInfo;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.lowdragmc.lowdraglib.utils.BlockInfo;
import it.unimi.dsi.fastutil.longs.LongConsumer;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.BitSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Builder's east-facing X/Y/Z axes correspond to the machine's front/up/right. */
final class MillenniumStructure {
    static final String ID = "millennium_stars";
    private static MultiblockShapeInfo preview;
    private static final BlockPattern[] PATTERNS = new BlockPattern[5];

    private MillenniumStructure() {}

    private static final class Layout {
        static final GTStructure GRID = GTStructureResources.load(new ResourceLocation(GTDishanhaiMod.MOD_ID, ID));
        static final BlockPos CONTROLLER = anchor();
        static final BitSet[] COLUMNS = {null, new BitSet(), new BitSet(), new BitSet(), new BitSet()};
        static final BitSet SHELL = new BitSet();
        static final List<List<Cell>> ADDITIONS = List.of(List.of(), List.of(),
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        static final Map<Integer, Map<String, Integer>> BILLS = new HashMap<>();
        static final Map<Character, String> NAMES = new HashMap<>();

        static {
            var palette = GRID.metadata().getAsJsonObject("palette");
            for (char symbol = 'B'; symbol <= 'I'; symbol++) {
                String id = palette.getAsJsonObject(String.valueOf(symbol)).get("Name").getAsString();
                NAMES.put(symbol, "block." + id.replace(':', '.'));
            }
            for (int layer = 2; layer <= 4; layer++) BILLS.put(layer, new LinkedHashMap<>());
            // Index the source once. Empty space must never require a chunk or dirty a render section.
            for (int z = 0; z < GRID.depth(); z++) {
                for (int y = 0; y < GRID.height(); y++) {
                    String row = GRID.row(z, y);
                    int start = (z * GRID.height() + y) * GRID.width();
                    for (int x = 0; x < row.length(); x++) {
                        char symbol = row.charAt(x);
                        if (symbol == ' ') continue;
                        int layer = layer(x, y, z, symbol);
                        for (int grade = layer; grade <= 4; grade++) COLUMNS[grade].set(z * GRID.width() + x);
                        if (layer > 1) {
                            ADDITIONS.get(layer).add(new Cell(x - CONTROLLER.getX(), y - CONTROLLER.getY(),
                                    z - CONTROLLER.getZ(), symbol));
                            BILLS.get(layer).merge(NAMES.get(symbol), 1, Integer::sum);
                        }
                        if (moving(symbol)) SHELL.set(start + x);
                    }
                }
            }
        }

        static int layer(int x, int y, int z, char symbol) {
            if (!moving(symbol)) return 1;
            return shellGrade(x - CONTROLLER.getX() + MillenniumGeometry.CONTROLLER_OFFSET,
                    y - CONTROLLER.getY(), z - CONTROLLER.getZ());
        }

        private static BlockPos anchor() {
            var p = GRID.metadata().getAsJsonArray("controller");
            return new BlockPos(p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt());
        }
    }

    // The four shells are separated by empty radial bands. The core and the light cage belong to stage I.
    private static int shellGrade(int x, int y, int z) {
        int squared = x * x + y * y + z * z;
        if (squared < 30 * 30 || squared > 100 * 100) return 1;
        if (squared > 72 * 72) return 2;
        return squared > 51 * 51 ? 3 : 4;
    }

    record Cell(int ahead, int dy, int right, char symbol) {
        BlockPos world(BlockPos controller, Direction front) {
            int fx = front.getStepX(), fz = front.getStepZ();
            return controller.offset(ahead * fx - right * fz, dy, ahead * fz + right * fx);
        }
        String name() { return Layout.NAMES.get(symbol); }
    }

    static List<Cell> additions(int grade) {
        return grade < 2 || grade > 4 ? List.of() : Collections.unmodifiableList(Layout.ADDITIONS.get(grade));
    }

    static Map<String, Integer> bill(int grade) { return Collections.unmodifiableMap(Layout.BILLS.get(grade)); }

    static BlockPattern pattern(MultiblockMachineDefinition definition) { return pattern(definition, 1); }

    static synchronized BlockPattern pattern(MultiblockMachineDefinition definition, int grade) {
        grade = Math.min(grade, 4);
        if (PATTERNS[grade] != null) return PATTERNS[grade];
        var palette = new HashMap<Character, TraceabilityPredicate>();
        DShanhaiBlocks.MILLENNIUM_SHELL.forEach((symbol, block) -> palette.put(symbol, Predicates.blocks(block.get())));
        var controller = definition.getBlock();
        // The open rest pose can fit near a build limit even when its rotating envelope cannot.
        var anchor = new TraceabilityPredicate(state -> state.getBlockState().is(controller)
                && (!(state.world instanceof ServerLevel level) || fitsHeight(level, state.controllerPos.getY())),
                () -> new BlockInfo[]{BlockInfo.fromBlock(controller)});
        palette.put('~', Predicates.controller(anchor));
        palette.put('J', Predicates.blocks(DShanhaiBlocks.MILLENNIUM_DOCK.get()));
        DShanhaiMachines.MILLENNIUM_PORTS.keySet().forEach(symbol ->
                palette.put(symbol, Predicates.blocks(MillenniumControlPanel.candidates(symbol))));
        palette.put('.', Predicates.air());
        palette.put(' ', Predicates.any());
        var grid = Layout.GRID;
        var cells = new TraceabilityPredicate[grid.depth()][grid.height()][];
        fillRows(cells, grade, row -> {
            var result = new TraceabilityPredicate[row.length()];
            for (int x = 0; x < row.length(); x++) result[x] = palette.get(row.charAt(x));
            return result;
        });
        int[][] repetitions = new int[grid.depth()][2];
        for (var range : repetitions) range[0] = range[1] = 1;
        BlockPos at = Layout.CONTROLLER;
        int z = at.getZ();
        // All aisles occur once, so the controller's min and max depth both equal its actual depth.
        return PATTERNS[grade] = new BlockPattern(cells, new RelativeDirection[]{RelativeDirection.FRONT,
                RelativeDirection.UP, RelativeDirection.RIGHT}, repetitions, new int[]{at.getX(), at.getY(), z, z, z});
    }

    static synchronized List<MultiblockShapeInfo> previews(MultiblockMachineDefinition definition) {
        // GTLCore estimates every array slot as a separate block, which evicts this shape on every request.
        if (preview != null) return List.of(preview);
        var palette = new HashMap<Character, BlockInfo>();
        DShanhaiBlocks.MILLENNIUM_SHELL.forEach((symbol, block) -> palette.put(symbol, new BlockInfo(block.get())));
        palette.put('J', new BlockInfo(DShanhaiBlocks.MILLENNIUM_DOCK.get()));
        DShanhaiMachines.MILLENNIUM_PORTS.keySet().forEach(symbol -> palette.put(symbol,
                new BlockInfo(MillenniumControlPanel.suggested(symbol).defaultBlockState()
                        .setValue(BlockStateProperties.FACING, Direction.NORTH), true)));
        palette.put('.', BlockInfo.EMPTY);
        // GTLCore uses null for unconstrained cells. EMPTY would add 11 million air entries to JEI's block map.
        var north = definition.getBlock().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        palette.put('~', new BlockInfo(north, true));
        // GT displays the north-facing shape as [x][y][z]. Local +X is north and local +Z is east.
        var blocks = new BlockInfo[Layout.GRID.depth()][Layout.GRID.height()][];
        fillRows(blocks, 1, row -> {
            var result = new BlockInfo[row.length()];
            for (int x = 0; x < row.length(); x++) result[row.length() - x - 1] = palette.get(row.charAt(x));
            return result;
        });
        preview = new MultiblockShapeInfo(blocks);
        return List.of(preview);
    }

    /** Like the source grid, the native GT pattern and preview share identical rows. */
    private static <T> void fillRows(T[][][] target, int grade, Function<String, T[]> build) {
        var rows = new HashMap<String, T[]>();
        for (int z = 0; z < target.length; z++) {
            for (int y = 0; y < target[z].length; y++) {
                String row = Layout.GRID.row(z, y);
                char[] filtered = null;
                for (int x = 0; grade < 4 && x < row.length(); x++) {
                    if (Layout.layer(x, y, z, row.charAt(x)) <= grade) continue;
                    if (filtered == null) filtered = row.toCharArray();
                    filtered[x] = ' ';
                }
                target[z][y] = rows.computeIfAbsent(filtered == null ? row : new String(filtered), build);
            }
        }
    }

    static boolean fitsHeight(LevelHeightAccessor level, int y) {
        return y - MillenniumGeometry.SWEEP_RADIUS >= level.getMinBuildHeight()
                && y + MillenniumGeometry.SWEEP_RADIUS < level.getMaxBuildHeight();
    }

    static char symbolAt(BlockPos controller, Direction front, BlockPos pos) {
        return symbolAt(controller, front, pos, 4);
    }

    static char symbolAt(BlockPos controller, Direction front, BlockPos pos, int grade) {
        int dx = pos.getX() - controller.getX(), dz = pos.getZ() - controller.getZ();
        int x = Layout.CONTROLLER.getX() + dx * front.getStepX() + dz * front.getStepZ();
        int y = Layout.CONTROLLER.getY() + pos.getY() - controller.getY();
        int z = Layout.CONTROLLER.getZ() + dz * front.getStepX() - dx * front.getStepZ();
        var grid = Layout.GRID;
        if (x < 0 || y < 0 || z < 0 || x >= grid.width() || y >= grid.height() || z >= grid.depth()) return ' ';
        char symbol = grid.row(z, y).charAt(x);
        return Layout.layer(x, y, z, symbol) <= grade ? symbol : ' ';
    }

    static boolean moving(char symbol) {
        return symbol >= 'B' && symbol <= 'I';
    }

    static boolean port(char symbol) {
        return symbol >= 'K' && symbol <= 'Q';
    }

    static boolean matches(char symbol, BlockState state) {
        return switch (symbol) {
            case ' ' -> true;
            case '.' -> state.isAir();
            case 'J' -> state.is(DShanhaiBlocks.MILLENNIUM_DOCK.get());
            case '~' -> state.is(DShanhaiMachines.MILLENNIUM_STARS.getBlock());
            default -> port(symbol) ? MillenniumControlPanel.accepts(state.getBlock())
                    : state.is(DShanhaiBlocks.MILLENNIUM_SHELL.get(symbol).get());
        };
    }

    static long[] requiredChunks(BlockPos controller, Direction front) {
        return requiredChunks(controller, front, 4);
    }

    static long[] requiredChunks(BlockPos controller, Direction front, int grade) {
        var chunks = new LongOpenHashSet();
        int fx = front.getStepX(), fz = front.getStepZ();
        int width = Layout.GRID.width();
        var columns = Layout.COLUMNS[Math.min(grade, 4)];
        for (int i = columns.nextSetBit(0); i >= 0; i = columns.nextSetBit(i + 1)) {
            int ahead = i % width - Layout.CONTROLLER.getX();
            int right = i / width - Layout.CONTROLLER.getZ();
            chunks.add(ChunkPos.asLong(SectionPos.blockToSectionCoord(controller.getX() + ahead * fx - right * fz),
                    SectionPos.blockToSectionCoord(controller.getZ() + ahead * fz + right * fx)));
        }
        return chunks.toLongArray();
    }

    static void forEachShellSection(BlockPos controller, Direction front, LongConsumer visitor) {
        var sections = new LongOpenHashSet();
        int fx = front.getStepX(), fz = front.getStepZ();
        int width = Layout.GRID.width(), height = Layout.GRID.height();
        var shell = Layout.SHELL;
        for (int i = shell.nextSetBit(0); i >= 0;) {
            int row = i / width;
            int column = i % width;
            int ahead = column - Layout.CONTROLLER.getX();
            int right = row / height - Layout.CONTROLLER.getZ();
            int dy = row % height - Layout.CONTROLLER.getY();
            int x = controller.getX() + ahead * fx - right * fz;
            int z = controller.getZ() + ahead * fz + right * fx;
            sections.add(SectionPos.asLong(SectionPos.blockToSectionCoord(x),
                    SectionPos.blockToSectionCoord(controller.getY() + dy),
                    SectionPos.blockToSectionCoord(z)));
            // All remaining cells in this row and section share the same dirty flag.
            int local = SectionPos.sectionRelative(fx != 0 ? x : z);
            int step = fx + fz > 0 ? SectionPos.SECTION_SIZE - local : local + 1;
            i = shell.nextSetBit(i + Math.min(step, width - column));
        }
        sections.forEach(visitor);
    }
}
