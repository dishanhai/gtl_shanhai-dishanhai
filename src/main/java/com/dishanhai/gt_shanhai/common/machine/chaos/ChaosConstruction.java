package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.item.DShanhaiItems;
import com.dishanhai.gt_shanhai.common.item.ShanhaiUltimateTerminalConfig;
import com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiTerminalAeBinding;
import com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiTerminalMaterialService;
import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.dishanhai.gt_shanhai.config.OrbitalServerConfig;
import com.dishanhai.gt_shanhai.network.OrbitalMaterialPacket;
import com.dishanhai.gt_shanhai.network.OrbitalVisualPacket;
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork;
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Predicate;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
public final class ChaosConstruction {
    private static final String TEXT = "gt_shanhai.chaos.";
    private static final String SAVE_ID = "gt_shanhai_chaos_construction";
    private static final String ORBITAL = "orbital";
    static final int ORBITAL_HEIGHT = 112;
    private static final String ORBITAL_TEXT = ChaosDeviceBlock.TEXT;
    private static final TagKey<net.minecraft.world.item.Item> FEEDSTOCK = TagKey.create(Registries.ITEM,
            new ResourceLocation(GTDishanhaiMod.MOD_ID, "chaos_feedstock"));
    private static final Map<String, Integer> SIZES = Map.of("small", 64, "standard", 97, "full", 256, ORBITAL, 128,
            OrbitalLayout.LEGACY_BUILD, 128, OrbitalLayout.RIFT.preset, 128, OrbitalLayout.SEALED.preset, 128);
    private static final List<String> MODES = List.of("dormant", "initializing", "running", "deep", "converging", "unstable");
    private static final Map<String, CompletableFuture<ChaosStructure>> ARCHIVES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final int READ_BUDGET = 4096, WRITE_BUDGET = 1024;
    private static final int SECTION_LIMIT = 12;
    private static final int EFFECT_TRACKING_RANGE = 416;
    private static final TicketType<BlockPos> TERMINAL_CHUNK = TicketType.create("shanhai_chaos_terminal", BlockPos::compareTo, 100);
    private static final ShanhaiTerminalMaterialService MATERIALS = new ShanhaiTerminalMaterialService();

    private ChaosConstruction() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("shanhai").then(Commands.literal("chaos")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("build").then(Commands.argument("size", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(SIZES.keySet(), builder))
                        .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                .executes(c -> start(c.getSource(), StringArgumentType.getString(c,"size"),
                                        BlockPosArgument.getBlockPos(c,"origin"), 0, null))
                                .then(Commands.literal("facing").then(Commands.argument("facing", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("north", "east", "south", "west"), builder))
                                        .executes(c -> startFacing(c, 0))
                                        .then(Commands.argument("stage", IntegerArgumentType.integer(1, 8))
                                                .executes(c -> startFacing(c, IntegerArgumentType.getInteger(c,"stage"))))))
                                .then(Commands.argument("stage", IntegerArgumentType.integer(1, 8))
                                        .executes(c -> start(c.getSource(), StringArgumentType.getString(c,"size"),
                                                BlockPosArgument.getBlockPos(c,"origin"), IntegerArgumentType.getInteger(c,"stage"), null))))))
                .then(Commands.literal("status").executes(c -> report(c.getSource())))
                .then(Commands.literal("pause").executes(c -> pause(c.getSource(), true)))
                .then(Commands.literal("resume").executes(c -> pause(c.getSource(), false)))
                .then(Commands.literal("cancel").executes(c -> cancel(c.getSource())))
                .then(Commands.literal("check").executes(c -> check(c.getSource())))
                .then(Commands.literal("mode").then(Commands.argument("state", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(MODES, builder))
                        .executes(c -> mode(c.getSource(), StringArgumentType.getString(c,"state")))))));
    }

    private static int startFacing(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context, int stage)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var front = Direction.byName(StringArgumentType.getString(context, "facing"));
        if (front == null || !front.getAxis().isHorizontal()) return fail(context.getSource(), "orbital.facing_invalid");
        return start(context.getSource(), StringArgumentType.getString(context,"size"),
                BlockPosArgument.getBlockPos(context,"origin"), stage, front);
    }

    private static int fail(CommandSourceStack source, String key, Object... arguments) {
        source.sendFailure(Component.translatable(TEXT+key, arguments));
        return 0;
    }

    private static int start(CommandSourceStack source, String size, BlockPos origin, int stage, Direction requestedFacing) {
        Integer radius = SIZES.get(size);
        if (radius == null) return fail(source, "size");
        ServerLevel level = source.getLevel();
        var layout = OrbitalLayout.forBuild(size, null);
        int height = layout != null ? ORBITAL_HEIGHT : radius;
        if (!inside(level, origin, radius, height)) return fail(source, "bounds", radius,
                level.getMinBuildHeight(), level.getMaxBuildHeight()-1);
        if (requestedFacing != null && requestedFacing != Direction.NORTH && (layout == null || !layout.rift()))
            return fail(source, "orbital.fixed_legacy_facing");
        if (layout != null) {
            var sites = orbitalSites(level);
            if (ORBITAL.equals(size)) {
                var existing = sites.byOrigin.get(origin);
                if (existing != null) {
                    layout = OrbitalLayout.forBuild(size, existing.layout());
                } else {
                    var legacyController = origin.offset(OrbitalLayout.LEGACY.controller());
                    if (orbitalController(level, legacyController) != null
                            && recognizeUnregisteredLayout(level, legacyController) == OrbitalLayout.LEGACY) {
                        layout = OrbitalLayout.LEGACY;
                    }
                }
            }
            if (requestedFacing != null && requestedFacing != Direction.NORTH && !layout.rift())
                return fail(source,"orbital.fixed_legacy_facing");
            var existing = sites.byOrigin.get(origin);
            var orientation = existing == null ? layout.orientation(requestedFacing) : existing.orientation;
            if (existing == null && requestedFacing == null && layout.rift()) {
                OrbitalOrientation discovered = null;
                for (var option : OrbitalOrientation.values()) {
                    var controller = orbitalController(level, option.world(origin, layout.controller()));
                    if (controller != null && controller.getFrontFacing() == option.front()) {
                        if (discovered != null) return fail(source, "existing");
                        discovered = option;
                    }
                }
                if (discovered != null) orientation = discovered;
            }
            if (requestedFacing != null && existing != null && layout.orientation(requestedFacing) != orientation)
                return fail(source, "orbital.facing_changed");
            Job site = sites.getOrRegister(origin, layout, orientation);
            if (site == null) return fail(source, "existing");
            if (site.active) return fail(source, "busy");
            site.requestedStage = stage;
            site.start(false);
            sites.setDirty();
            return report(source, site);
        }
        Job job = job(level);
        if (!job.size.isEmpty() && (!job.size.equals(size) || !job.origin.equals(origin))) return fail(source, "existing");
        if (job.active) return fail(source, "busy");
        job.size = size;
        job.origin = origin.immutable();
        job.requestedStage = stage;
        job.start(false);
        return report(source, job);
    }

    private static int check(CommandSourceStack source) {
        Job job = selectedJob(source);
        if (job.size.isEmpty()) return fail(source, "empty");
        if (job.active) return fail(source, "busy");
        job.requestedStage = 0;
        job.start(true);
        return report(source);
    }

    public static void useTerminal(ServerPlayer player, BlockPos controller, ItemStack terminal, boolean verify) {
        ServerLevel level = player.serverLevel();
        var source = player.createCommandSourceStack();
        if (player.isSpectator() || !level.hasChunkAt(controller) || !level.mayInteract(player, controller)
                || (!verify && !MachineEditAccess.allowed(player, controller))) return;
        var layout = orbitalLayout(level, controller);
        var orientation = archiveOrientation(level, controller, layout);
        BlockPos origin = layout.origin(controller, orientation);
        if (!inside(level, origin, SIZES.get(ORBITAL), ORBITAL_HEIGHT)) {
            int offset = controller.getY() - origin.getY();
            int min = level.getMinBuildHeight() + ORBITAL_HEIGHT + offset;
            int max = level.getMaxBuildHeight() - 1 - ORBITAL_HEIGHT + offset;
            if (controller.getY() < min || controller.getY() > max) {
                fail(source, "orbital.controller_height", min, max);
            } else {
                fail(source, "bounds", SIZES.get(ORBITAL), level.getMinBuildHeight(), level.getMaxBuildHeight() - 1);
            }
            return;
        }
        var sites = orbitalSites(level);
        Job site = sites.getOrRegister(origin, layout, orientation);
        if (site == null) { fail(source, "existing"); return; }
        if (site.active && (!site.paused || !player.getUUID().equals(site.operator))) {
            report(source, site);
            return;
        }
        if (!verify && isOrbitalFormed(level, controller)) {
            report(source, site);
            return;
        }
        site.requestedStage = 0;
        site.start(verify);
        site.operator = player.getUUID();
        site.useAe = !verify && ShanhaiUltimateTerminalConfig.isAeMode(terminal);
        sites.setDirty();
        report(source, site);
    }

    static OrbitalLayout orbitalLayout(ServerLevel level, BlockPos controller) {
        var site = orbitalSites(level).findController(controller);
        return site == null ? recognizeUnregisteredLayout(level, controller) : site.layout();
    }

    static OrbitalOrientation archiveOrientation(ServerLevel level, BlockPos controller, OrbitalLayout layout) {
        var site = orbitalSites(level).findController(controller);
        if (site != null) return site.orientation;
        // Reading the block entity here re-enters onLoad during LevelChunk registration.
        return layout.orientation(level.hasChunkAt(controller)
                ? level.getBlockState(controller).getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).orElse(null)
                : null);
    }

    static boolean canChangeFacing(ServerLevel level, BlockPos controller, Direction front) {
        var site = orbitalSites(level).findController(controller);
        return site == null || !site.layout().rift() || front == site.orientation.front();
    }

    static OrbitalLayout recognizeUnregisteredLayout(Level level, BlockPos controller) {
        // Select only from loaded evidence; formation still requires the complete archive.
        return OrbitalLayout.recognizeUnregistered(controller, (position, block) -> {
            if (!level.hasChunkAt(position)) return false;
            var key = BuiltInRegistries.BLOCK.getKey(level.getBlockState(position).getBlock());
            return key.getNamespace().equals("gt_shanhai") && key.getPath().equals(block);
        });
    }

    static void onOrbitalLoaded(ServerLevel level, OrbitalControllerMachine machine) {
        var layout = orbitalLayout(level,machine.getPos());
        var orientation = archiveOrientation(level,machine.getPos(),layout);
        if (inside(level, layout.origin(machine.getPos(), orientation), SIZES.get(ORBITAL), ORBITAL_HEIGHT)) {
            var sites = orbitalSites(level);
            if (sites.controllers.add(machine)) sites.scanOrder = null;
        }
    }

    static void onOrbitalUnloaded(ServerLevel level, OrbitalControllerMachine machine) {
        var sites = orbitalSites(level);
        if (sites.controllers.remove(machine)) sites.scanOrder = null;
        var site = sites.findController(machine.getPos());
        if (site != null && site.scan != null && site.scan.lastController == machine) site.disposeScan(level);
    }

    public static void onOrbitalBlockWrite(LevelChunk chunk, BlockPos position) {
        OrbitalStructureScan.invalidateCheckedCell(chunk, position);
    }

    @SubscribeEvent
    public static void onOrbitalChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || orbitalSites(level).controllers.isEmpty()) return;
        // Casings/required air have no GT part block entity to issue the normal unload callback.
        var saved = MultiblockWorldSavedData.getOrCreate(level);
        for (var state : saved.getControllerInChunk(event.getChunk().getPos())) {
            if (state instanceof OrbitalStructureScan scan
                    && scan.lastController instanceof OrbitalControllerMachine machine) {
                machine.onRequiredChunkUnload(scan);
            }
        }
    }

    @SubscribeEvent
    public static void onOrbitalLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) OrbitalStructureScan.forgetLevel(level);
    }

    static void publishFirstOrbitalFault(ServerLevel level, OrbitalControllerMachine machine, OrbitalStructureScan scan) {
        var origin = scan.origin;
        var error = scan.error;
        if (orbitalSites(level).byOrigin.containsKey(origin) || error == null
                || error == MultiblockState.UNINIT_ERROR || error == MultiblockState.UNLOAD_ERROR
                || !level.hasChunkAt(scan.getPos())) return;
        // A controller may have been assembled with the generic terminal before it is registered.
        // Report the real obstruction to its block's watchers, without enrolling a site or loading its area.
        if (level.getBlockEntity(machine.getPos()) instanceof OrbitalControllerBlockEntity entity) {
            var receipt = new CompoundTag();
            receipt.putLong("origin", origin.asLong());
            receipt.putString("layout", scan.layout.preset);
            scan.orientation.write(receipt);
            receipt.putString("state", "fault");
            receipt.putLong("stateSince", level.getGameTime());
            receipt.putLong("faultPos", scan.getPos().asLong());
            receipt.putString("fault", Component.Serializer.toJson(error.getErrorInfo()));
            entity.publish(receipt);
        }
    }

    static void onOrbitalFormed(ServerLevel level, BlockPos controller, OrbitalLayout layout, OrbitalOrientation orientation) {
        var sites = orbitalSites(level);
        var site = sites.getOrRegister(layout.origin(controller, orientation), layout, orientation);
        if (site == null) return;
        site.orbitalFault = null;
        if (!site.everCertified) {
            site.everCertified = true;
            sites.setDirty();
        }
    }

    private static OrbitalControllerMachine orbitalController(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && MetaMachine.getMachine(level, pos) instanceof OrbitalControllerMachine machine
                ? machine : null;
    }

    private static boolean isOrbitalFormed(ServerLevel level, BlockPos pos) {
        var machine = orbitalController(level, pos);
        return machine != null && machine.checkPattern();
    }

    static boolean processingSamples(ServerLevel level, BlockPos pos) {
        var site = orbitalSites(level).findController(pos);
        if (site == null || site.active || !StarfallForecast.processing(site.orbit, site.lastSampleTick, level.getGameTime())
                || !isOrbitalFormed(level, pos) || site.orbitalChunks().stream()
                .anyMatch(chunk -> !level.getChunkSource().hasChunk(chunk.x, chunk.z))) return false;
        // A port may have disappeared since the last paid window, before the next scheduled sample.
        var topology = site.layout().topology();
        return topology.complete(topology.availability(level, site.origin, site.orientation));
    }

    private static int mode(CommandSourceStack source, String mode) {
        Job job = selectedJob(source);
        if (job.orbital()) return fail(source, "orbital.use_controller");
        if (!MODES.contains(mode)) return fail(source, "mode_unknown");
        if (!job.legacyCertified && !mode.equals("dormant")) return fail(source, "mode_unchecked");
        job.mode = mode;
        job.animationStart = source.getLevel().getGameTime();
        job.setDirty();
        return report(source);
    }

    private static int pause(CommandSourceStack source, boolean pause) {
        Job job = selectedJob(source);
        if (!job.active) return fail(source, "empty");
        job.paused = pause;
        if (pause) job.disposeScan(source.getLevel());
        job.setDirty();
        return report(source);
    }

    private static int cancel(CommandSourceStack source) {
        Job job = selectedJob(source);
        if (!job.active) return fail(source, "empty");
        job.disposeScan(source.getLevel());
        job.paused = false;
        job.finish(null);
        return report(source, job);
    }

    private static int report(CommandSourceStack source) {
        return report(source, selectedJob(source));
    }

    private static int report(CommandSourceStack source, Job job) {
        if (job.size.isEmpty()) return fail(source, "empty");
        Component state = Component.translatable(TEXT+(job.paused ? "state.paused" : job.active
                ? job.phase.name().toLowerCase(java.util.Locale.ROOT) : "state.idle"));
        Component status = Component.translatable(job.orbital() ? ORBITAL_TEXT+"construction" : TEXT+"status",
                job.size, job.origin.toShortString(), state, job.visited, job.placed, job.orbital()
                        ? job.reportedOrbitalState(source.getLevel()) : Component.translatable(TEXT+"mode."+job.mode));
        source.sendSuccess(() -> status, false);
        if (job.detail != null) source.sendSuccess(() -> job.detail, false);
        if (job.waiting != null) source.sendSuccess(() -> Component.translatable(TEXT+"waiting", job.waiting.toShortString()), false);
        return 1;
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        Job job = job(level);
        if (job.active && !job.paused) job.work(level);
        if (!job.changes.isEmpty()) job.checkChanges(level);
        if (job.legacyCertified && !job.mode.equals("dormant") && level.getGameTime()%10 == 0) job.pulse(level);
        orbitalSites(level).tick(level);
    }

    @SubscribeEvent
    public static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) syncOrbital(player);
    }

    @SubscribeEvent
    public static void playerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) syncOrbital(player);
    }

    private static void syncOrbital(ServerPlayer player) {
        var level = player.serverLevel();
        var sites = orbitalSites(level);
        ShanhaiNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), sites.materials(level));
        sites.syncVisuals(level, player, true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void breakBlock(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level) queue(level, event.getPos());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void placeBlock(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level) queue(level, event.getPos());
    }

    @SubscribeEvent
    public static void explosion(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level) {
            for (BlockPos position : event.getAffectedBlocks()) queue(level, position);
        }
    }

    private static void queue(ServerLevel level, BlockPos pos) {
        job(level).queue(pos);
    }

    private static Job job(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Job::load, Job::new, SAVE_ID);
    }

    private static OrbitalSites orbitalSites(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(OrbitalSites::load, OrbitalSites::new, "gt_shanhai_chaos_orbital");
    }

    private static Job selectedJob(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos position = BlockPos.containing(source.getPosition());
        Job legacy = job(level);
        if (!legacy.size.isEmpty() && legacy.origin.equals(position)) return legacy;
        Job site = orbitalSites(level).nearestSite(position);
        return site == null ? legacy : site;
    }

    private static boolean inside(ServerLevel level, BlockPos origin, int radius, int height) {
        long minX = (long) origin.getX()-radius, maxX = (long) origin.getX()+radius;
        long minZ = (long) origin.getZ()-radius, maxZ = (long) origin.getZ()+radius;
        var border = level.getWorldBorder();
        return minX >= Math.max(-30_000_000, border.getMinX()) && maxX < Math.min(30_000_000, border.getMaxX())
                && minZ >= Math.max(-30_000_000, border.getMinZ()) && maxZ < Math.min(30_000_000, border.getMaxZ())
                && (long) origin.getY()-height >= level.getMinBuildHeight()
                && (long) origin.getY()+height < level.getMaxBuildHeight();
    }

    private static CompletableFuture<ChaosStructure> archive(String size) {
        return ARCHIVES.computeIfAbsent(size, key -> CompletableFuture.supplyAsync(() -> {
            try {
                return ChaosStructure.load(key);
            } catch (IOException failure) {
                throw new CompletionException(failure);
            }
        }));
    }

    static ChaosStructure orbitalStructure() { return orbitalStructure(OrbitalLayout.LEGACY); }

    static CompletableFuture<ChaosStructure> orbitalArchive(OrbitalLayout layout) {
        return archive(layout.preset);
    }

    static ChaosStructure orbitalStructure(OrbitalLayout layout) {
        return orbitalArchive(layout).join();
    }

    public static String orbitalModuleAt(BlockPos relative, ResourceLocation block) {
        return orbitalModuleAt(relative, block, false);
    }

    public static String orbitalModuleAt(BlockPos relative, ResourceLocation block, boolean rift) {
        return orbitalModuleAt(relative, block, rift, false);
    }

    public static String orbitalModuleAt(BlockPos relative, ResourceLocation block, boolean rift, boolean sealed) {
        var future = archive((sealed ? OrbitalLayout.SEALED : rift ? OrbitalLayout.RIFT : OrbitalLayout.LEGACY).preset);
        if (!future.isDone() || future.isCompletedExceptionally()) return null;
        var structure = future.join();
        int x = relative.getX(), y = relative.getY(), z = relative.getZ();
        var sections = structure.index.get(new ChaosStructure.SectionKey(x>>4,y>>4,z>>4));
        if (sections == null) return null;
        int local = (y&15)<<8 | (z&15)<<4 | (x&15);
        for (var section : sections) {
            if (section.stage() == ChaosStructure.CLEARANCE) continue;
            int index = findEntry(section, local);
            if (index < 0) continue;
            int entry = section.entries()[index];
            if (structure.palette[ChaosStructure.Section.material(entry)-1].equals(block.toString())) {
                return structure.parts[ChaosStructure.Section.part(entry)];
            }
        }
        return null;
    }

    private static int findEntry(ChaosStructure.Section section, int local) {
        int low = 0, high = section.entries().length;
        while (low < high) {
            int mid = (low+high)>>>1;
            if (ChaosStructure.Section.cell(section.entries()[mid]) < local) low = mid+1;
            else high = mid;
        }
        return low < section.entries().length && ChaosStructure.Section.cell(section.entries()[low]) == local
                ? low : -1;
    }

    private enum Phase { PLACING, VERIFYING }

    private static final class OrbitalSites extends SavedData {
        final Map<BlockPos, Job> byOrigin = new LinkedHashMap<>();
        final Set<OrbitalControllerMachine> controllers = new LinkedHashSet<>();
        private Set<BlockPos> animatedOrigins = Set.of();
        private final Map<UUID, List<CompoundTag>> sentVisuals = new HashMap<>();
        // Capture membership once per change; a registration callback cannot mutate a running traversal.
        private Job[] workOrder;
        private OrbitalControllerMachine[] scanOrder;
        int next;
        int nextAutomatic;

        static OrbitalSites load(CompoundTag tag) {
            var result = new OrbitalSites();
            var sites = tag.getList("sites", Tag.TAG_COMPOUND);
            for (int i = 0; i < sites.size(); i++) {
                Job site = Job.load(sites.getCompound(i));
                if (site.orbital()) result.byOrigin.put(site.origin, site);
            }
            return result;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            var sites = new ListTag();
            byOrigin.values().forEach(site -> sites.add(site.save(new CompoundTag())));
            tag.put("sites", sites);
            return tag;
        }

        Job nearestSite(BlockPos pos) {
            if (byOrigin.isEmpty()) return null;
            Job nearest = null;
            double distance = Double.POSITIVE_INFINITY;
            int radius = SIZES.get(ORBITAL);
            for (Job site : byOrigin.values()) {
                BlockPos relative = pos.subtract(site.origin);
                if (Math.abs(relative.getX()) > radius || Math.abs(relative.getY()) > ORBITAL_HEIGHT
                        || Math.abs(relative.getZ()) > radius) continue;
                double candidate = relative.distSqr(site.orientation.rotate(site.layout().controller()));
                if (candidate < distance) {
                    nearest = site;
                    distance = candidate;
                }
            }
            return nearest;
        }

        Job findController(BlockPos position) {
            Job site = byOrigin.get(OrbitalLayout.LEGACY.origin(position));
            if (site != null && site.layout() == OrbitalLayout.LEGACY) return site;
            for (var orientation : OrbitalOrientation.values()) {
                site = byOrigin.get(OrbitalLayout.RIFT.origin(position, orientation));
                if (site != null && site.layout().rift() && site.orientation == orientation) return site;
            }
            return null;
        }

        Job getOrRegister(BlockPos origin, OrbitalLayout layout, OrbitalOrientation orientation) {
            var existing = byOrigin.get(origin);
            if (existing != null) return existing.layout() == layout && existing.orientation == orientation ? existing : null;
            var position = orientation.world(origin, layout.controller());
            if (findController(position) != null) return null;
            Job site = new Job();
            site.size = layout.preset;
            site.orientation = orientation;
            site.origin = origin.immutable();
            byOrigin.put(site.origin, site);
            workOrder = null;
            return site;
        }

        void tick(ServerLevel level) {
            long gameTick = level.getGameTime();
            boolean worked = (gameTick & 1) == 0 && advanceAutomatic(level);
            if (byOrigin.isEmpty()) {
                if (!worked) advanceAutomatic(level);
                return;
            }
            if (workOrder == null) workOrder = byOrigin.values().toArray(Job[]::new);
            Job[] sites = workOrder;
            for (int i = 0; !worked && i < sites.length; i++) {
                int index = (next+i)%sites.length;
                Job site = sites[index];
                if (site.active && !site.paused) {
                    site.work(level);
                    if (!site.active && site.operator != null) {
                        var operator = level.getPlayerByUUID(site.operator);
                        if (operator instanceof ServerPlayer player) report(player.createCommandSourceStack(), site);
                    }
                    next = (index+1)%sites.length;
                    worked = true;
                }
            }
            if (!worked) advanceAutomatic(level);
            int phase = Math.floorMod(gameTick, OrbitalComputation.WINDOW_TICKS);
            for (Job site : sites) {
                if (phase == site.operationPhase()) site.operate(level);
                if (site.isDirty()) {
                    setDirty();
                    site.setDirty(false);
                }
            }
            if (phase == 0) {
                var current = new HashSet<BlockPos>();
                for (Job site : sites) {
                    if (site.materialsRunning(level)) current.add(site.origin);
                }
                if (!current.equals(animatedOrigins)) {
                    animatedOrigins = Set.copyOf(current);
                    ShanhaiNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), materials(level));
                }
                sentVisuals.keySet().removeIf(id -> level.getPlayerByUUID(id) == null);
                for (var player : level.players()) syncVisuals(level, player, false);
            }
        }

        private boolean advanceAutomatic(ServerLevel level) {
            if (controllers.isEmpty()) return false;
            if (scanOrder == null) scanOrder = controllers.toArray(OrbitalControllerMachine[]::new);
            var machines = scanOrder;
            for (int i = 0; i < machines.length; i++) {
                int index = (nextAutomatic + i) % machines.length;
                var machine = machines[index];
                var layout = orbitalLayout(level, machine.getPos());
                var origin = layout.origin(machine.getPos(), archiveOrientation(level, machine.getPos(), layout));
                var job = byOrigin.get(origin);
                if (job != null && (job.active || job.layout() != layout)) {
                    machine.stopAutomaticScan(level);
                    continue;
                }
                if (!machine.needsAutomaticScan() || !inside(level, origin, SIZES.get(ORBITAL), ORBITAL_HEIGHT)
                        || orbitalController(level, machine.getPos()) != machine) continue;
                boolean usedBudget = machine.advanceAutomaticScan(level, READ_BUDGET);
                if (usedBudget) {
                    nextAutomatic = (index + 1) % machines.length;
                    return true;
                }
            }
            return false;
        }

        OrbitalMaterialPacket materials(ServerLevel level) {
            return new OrbitalMaterialPacket(level.dimension().location(), List.copyOf(animatedOrigins));
        }

        void syncVisuals(ServerLevel level, ServerPlayer player, boolean entering) {
            List<CompoundTag> nearby = new ArrayList<>();
            for (var site : byOrigin.values()) {
                if (site.lastTelemetry != null && site.withinEffects(player.blockPosition())) nearby.add(site.lastTelemetry);
            }
            var prior = sentVisuals.getOrDefault(player.getUUID(), List.of());
            if (entering || !nearby.equals(prior)) {
                if (nearby.isEmpty()) sentVisuals.remove(player.getUUID());
                else sentVisuals.put(player.getUUID(), List.copyOf(nearby));
                ShanhaiNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                        new OrbitalVisualPacket(level.dimension().location(), nearby));
            }
        }
    }

    public static Component operationalState(OrbitalComputation operation) {
        return Component.translatable(ORBITAL_TEXT+"state."+operation.getState().name().toLowerCase(java.util.Locale.ROOT));
    }

    static void useOrbital(ServerLevel level, BlockPos position, ServerPlayer player, InteractionHand hand,
                           ChaosDeviceBlock.Device device) {
        if (hand != InteractionHand.MAIN_HAND || player.serverLevel() != level || player.isSpectator()) return;
        var sites = orbitalSites(level);
        if (device == ChaosDeviceBlock.Device.CONTROLLER) {
            if (!player.isShiftKeyDown() && player.getMainHandItem().isEmpty()) { OrbitalTerminalSessions.open(player, position); return; }
            var site = sites.findController(position);
            if (site == null) {
                player.displayClientMessage(Component.translatable(ORBITAL_TEXT+"terminal_hint"), true);
                return;
            }
            boolean formed = isOrbitalFormed(level, position);
            if (player.isShiftKeyDown() && formed) {
                if (!MachineEditAccess.allowed(player, position)) return;
                if (!site.orbit.getEnabled() && site.orbit.getCompleted() == Long.MAX_VALUE) {
                    player.displayClientMessage(orbitalReadout(site), true);
                    return;
                }
                site.toggle(level);
                sites.setDirty();
                player.displayClientMessage(Component.translatable(ORBITAL_TEXT+
                        (site.orbit.getEnabled() ? "start_requested" : "stop_requested")), true);
            } else if (site.active || !formed) {
                report(player.createCommandSourceStack(), site);
            } else {
                player.displayClientMessage(orbitalReadout(site), true);
            }
            return;
        }
        boolean bound = false;
        for (var port : CapturePort.ALL) {
            var site = sites.byOrigin.get(position.subtract(port.orientation().rotate(port.intake())));
            if (site == null || site.layout().rift() != port.rift() || site.orientation != port.orientation()) continue;
            bound = true;
            var stack = player.getItemInHand(hand);
            if (!stack.is(FEEDSTOCK)) {
                player.displayClientMessage(Component.translatable(ORBITAL_TEXT+"feedstock"), true);
                return;
            }
            if (!isOrbitalFormed(level, site.controller()) || !MachineEditAccess.allowed(player, position)
                    || !MachineEditAccess.allowed(player, site.controller())) continue;
            var topology = site.layout().topology();
            if (!topology.complete(topology.availability(level, site.origin, site.orientation))) continue;
            if (!site.orbit.offer(port.index())) {
                player.displayClientMessage(Component.translatable(ORBITAL_TEXT+"feed_full"), true);
                return;
            }
            if (!player.getAbilities().instabuild) stack.shrink(1);
            sites.setDirty();
            player.displayClientMessage(Component.translatable(ORBITAL_TEXT+"accepted", site.orbit.getPending()), true);
            return;
        }
        player.displayClientMessage(Component.translatable(ORBITAL_TEXT+(bound ? "port_unavailable" : "unbound")), true);
    }

    private record CapturePort(boolean rift, OrbitalOrientation orientation, BlockPos intake, BlockPos decomposer, int index) {
        static final List<CapturePort> ALL = build();
        private static List<CapturePort> build() {
            var ports = new ArrayList<CapturePort>();
            for (var layout : List.of(OrbitalLayout.LEGACY, OrbitalLayout.RIFT)) {
                var anchors = layout.topology().anchors;
                for (var entry : anchors.entrySet()) {
                    if (!entry.getKey().startsWith("capture_")) continue;
                    String index = entry.getKey().substring("capture_".length());
                    var decomposer = anchors.get("decomposer_" + index);
                    if (decomposer == null) continue;
                    for (var orientation : OrbitalOrientation.values())
                        if (layout.rift() || orientation == OrbitalOrientation.NORTH)
                            ports.add(new CapturePort(layout.rift(), orientation, entry.getValue().offset(),
                                    decomposer.offset(), Integer.parseInt(index)));
                }
            }
            return List.copyOf(ports);
        }
    }

    static CompoundTag terminalSnapshot(ServerPlayer player, BlockPos controller, ChaosSkyObservation sky) {
        var level = player.serverLevel();
        var site = orbitalSites(level).findController(controller);
        var layout = site == null ? orbitalLayout(level, controller) : site.layout();
        var orientation = site == null ? archiveOrientation(level, controller, layout) : site.orientation;
        var origin = layout.origin(controller, orientation);
        var data = new CompoundTag();
        if (site != null && site.lastTelemetry != null) for (String key : site.lastTelemetry.getAllKeys())
            if (!key.equals("drives")) data.put(key, site.lastTelemetry.get(key));
        if (site == null && level.getBlockEntity(controller) instanceof OrbitalControllerBlockEntity entity) {
            var observed=entity.telemetry();
            if (observed.contains("faultPos") && observed.getLong("origin") == origin.asLong()
                    && layout.preset.equals(observed.getString("layout")) && OrbitalOrientation.read(observed) == orientation) {
                for(String key:java.util.List.of("state","stateSince","faultPos","fault"))
                    if(observed.contains(key))data.put(key,observed.get(key));
                if(observed.contains("stateSince"))data.putLong("sampleTick",observed.getLong("stateSince"));
            }
        }
        data.putString("layout", layout.preset);
        orientation.write(data);
        data.putLong("origin", origin.asLong());
        data.putBoolean("registered", site != null);
        data.putBoolean("formed", isOrbitalFormed(level, controller));
        if (site != null) {
            data.putLong("sampleTick", site.lastSampleTick);
            data.putBoolean("enabled", site.orbit.getEnabled());
            data.putLong("controlRevision",site.controlRevision);
            data.putInt("bufferEnergy", site.orbit.getEnergy());
            data.putInt("branchCursor", site.orbit.getCursor());
            data.putInt("activeKernelVersion", site.orbit.getActiveKernelVersion());
            data.putInt("lastKernelVersion", site.orbit.getLastKernelVersion());
            data.putInt("newKernelVersion", OrbitalComputation.CURRENT_KERNEL);
            data.put("researchProof", site.orbit.researchProofSnapshot());
            data.putInt("perExtractor", OrbitalServerConfig.ENERGY_PER_EXTRACTOR.get());
            data.putInt("perWorker", OrbitalServerConfig.BRANCHES_PER_SAMPLE.get());
            // Only the authenticated terminal subscription calls this snapshot path.
            var window = site.orbit.workWindowSnapshot();
            if (window != null) data.put("workWindow", window);
            data.put("sky", sky.snapshot(player, site.universeSeed, site.origin.asLong(), site.firstComputeTick()));
        }
        return data;
    }

    static OrbitalTerminalPacket.Result setTerminalEnabled(ServerPlayer p, BlockPos pos, boolean enabled, long expected) {
        var level=p.serverLevel();var sites=orbitalSites(level);var site=sites.findController(pos);
        if(site==null || !p.getMainHandItem().isEmpty() || !MachineEditAccess.allowed(p,level,pos)
                || !isOrbitalFormed(level,pos))
            return OrbitalTerminalPacket.Result.DENIED;
        var result=OrbitalTerminalSessions.checkChange(expected,site.controlRevision,site.orbit.getEnabled(),enabled,site.lastSampleTick,level.getGameTime());
        if(result!=OrbitalTerminalPacket.Result.APPLIED)return result;
        if(enabled && site.orbit.getCompleted()==Long.MAX_VALUE)return OrbitalTerminalPacket.Result.DENIED;
        site.toggle(level);
        sites.setDirty();
        p.displayClientMessage(Component.translatable(ORBITAL_TEXT+(enabled ? "start_requested" : "stop_requested")), true);
        return result;
    }

    private static Component orbitalReadout(Job site) {
        return Component.translatable(ORBITAL_TEXT+"readout", operationalState(site.orbit), site.orbit.getLoad(),
                site.orbit.getPending(), site.orbit.getCompleted(), site.orbit.getLastPaths());
    }

    static BlockStateParser.BlockResult parseState(String state) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), state, false);
    }

    static boolean matches(BlockState actual, BlockStateParser.BlockResult expected) {
        return matches(actual, expected, OrbitalOrientation.NORTH);
    }

    static boolean matches(BlockState actual, BlockStateParser.BlockResult expected, OrbitalOrientation orientation) {
        if (!actual.is(expected.blockState().getBlock()) && !matchesLegacyAccessBlock(actual, expected.blockState())) {
            return false;
        }
        if (expected.properties().isEmpty()) return true;
        actual = actual.rotate(orientation.inverse().rotation());
        for (var property : expected.properties().entrySet())
            if (!actual.getValue(property.getKey()).equals(property.getValue())) return false;
        return true;
    }

    private static boolean matchesLegacyAccessBlock(BlockState actual, BlockState expected) {
        // Keep existing orbital sites valid when the original access blocks have the correct state.
        if (actual.is(Blocks.LADDER)) {
            return BuiltInRegistries.BLOCK.getKey(expected.getBlock()).equals(ChaosDeviceBlock.SERVICE_LADDER);
        }
        if (actual.is(Blocks.POLISHED_DEEPSLATE_STAIRS)) {
            return BuiltInRegistries.BLOCK.getKey(expected.getBlock()).equals(ChaosDeviceBlock.INDUSTRIAL_STAIRS);
        }
        return false;
    }

    record OrbitalFault(IMultiController controller, BlockPos position, Component message, long observedTick) {
        private static final int MAX_AGE_TICKS = 60;

        static OrbitalFault observe(OrbitalFault previous, IMultiController controller, long gameTick,
                                    Predicate<BlockPos> hasChunk) {
            if (controller == null) return null;
            var lock = controller.getPatternLock();
            if (!lock.tryLock()) {
                // GT is checking the pattern. Keep only a recent observation from this controller.
                return previous != null && previous.controller == controller && gameTick >= previous.observedTick
                        && gameTick - previous.observedTick <= MAX_AGE_TICKS && hasChunk.test(previous.position)
                        ? previous : null;
            }
            OrbitalFault observed;
            try {
                var state = controller.getMultiblockState();
                var error = state.error;
                if (error == null || error == MultiblockState.UNINIT_ERROR || error == MultiblockState.UNLOAD_ERROR) return null;
                observed = new OrbitalFault(controller, state.getPos(), error.getErrorInfo(), gameTick);
            } finally {
                lock.unlock();
            }
            return hasChunk.test(observed.position) ? observed : null;
        }
    }

    private static final class Job extends SavedData {
        private String size = "", mode = "dormant";
        private BlockPos origin = BlockPos.ZERO, waiting;
        private OrbitalOrientation orientation = OrbitalOrientation.NORTH;
        private boolean active, paused, verifyOnly, legacyCertified;
        private int requestedStage, group, cell;
        private long visited, placed, animationStart;
        private Phase phase = Phase.PLACING;
        private Component detail;
        private ChaosStructure structure;
        private BlockStateParser.BlockResult[] palette;
        private List<ChaosStructure.Section> readPlan = List.of(), writePlan = List.of();
        private List<ChunkPos> orbitalChunks;
        private long refreshTicketsAt = -1;
        private OrbitalStructureScan scan;
        private final Map<BlockPos, Long> changes = new LinkedHashMap<>();
        private final OrbitalComputation orbit = new OrbitalComputation();
        private boolean everCertified;
        private UUID operator;
        private boolean useAe;
        private CompoundTag lastTelemetry;
        private long lastSampleTick = -1, controlRevision = net.minecraft.util.RandomSource.create().nextLong();
        private OrbitalFault orbitalFault;
        private long universeSeed = net.minecraft.util.RandomSource.create().nextLong();
        private CompoundTag skyState;

        OrbitalLayout layout() { return OrbitalLayout.find(size); }
        boolean orbital() { return layout() != null; }
        BlockPos controller() { return orientation.world(origin, layout().controller()); }

        static Job load(CompoundTag tag) {
            Job job = new Job();
            String preset = tag.getString("size");
            if (!SIZES.containsKey(preset)) return job;
            job.size = preset;
            job.origin = BlockPos.of(tag.getLong("origin"));
            job.requestedStage = tag.getInt("stage");
            job.active = tag.getBoolean("active");
            job.paused = job.active;
            job.verifyOnly = tag.getBoolean("verify");
            if (job.verifyOnly || tag.getBoolean("verifying")) job.phase = Phase.VERIFYING;
            if (job.orbital()) {
                if (job.layout().rift()) job.orientation = OrbitalOrientation.read(tag);
                job.orbit.read(tag.getCompound("operation"));
                if (tag.getBoolean("recheckingSavedSite")) {
                    job.active = false;
                    job.paused = false;
                }
                job.everCertified = tag.getBoolean("everCertified") || tag.getBoolean("certified");
                if (tag.contains("universeSeed", Tag.TAG_LONG)) job.universeSeed = tag.getLong("universeSeed");
                if (tag.contains("skyVisual",Tag.TAG_COMPOUND)) job.skyState=tag.getCompound("skyVisual").copy();
                if (tag.hasUUID("operator")) job.operator = tag.getUUID("operator");
                job.useAe = tag.getBoolean("useAe");
            }
            return job;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putString("size", size);
            tag.putLong("origin", origin.asLong());
            tag.putInt("stage", requestedStage);
            tag.putBoolean("active", active);
            tag.putBoolean("verify", verifyOnly);
            tag.putBoolean("verifying", phase == Phase.VERIFYING);
            if (orbital()) {
                orientation.write(tag);
                tag.put("operation", orbit.save());
                tag.putBoolean("everCertified", everCertified);
                tag.putLong("universeSeed", universeSeed);
                if (skyState!=null) tag.put("skyVisual",skyState.copy());
                if (operator != null) tag.putUUID("operator", operator);
                tag.putBoolean("useAe", useAe);
            }
            return tag;
        }

        void start(boolean verify) {
            operator = null;
            useAe = false;
            verifyOnly = verify;
            paused = false;
            legacyCertified = false;
            mode = "dormant";
            active = true;
            detail = null;
            orbitalFault = null;
            visited = 0;
            placed = 0;
            changes.clear();
            structure = null;
            resetCursor(verify ? Phase.VERIFYING : Phase.PLACING);
            setDirty();
        }

        private void resetCursor(Phase next) {
            phase = next;
            group = 0;
            cell = 0;
            waiting = null;
        }

        private boolean prepare() {
            if (structure != null) return true;
            var future = archive(size);
            if (!future.isDone()) return false;
            try {
                structure = future.join();
                palette = new BlockStateParser.BlockResult[structure.palette.length+1];
                for (int i = 1; i < palette.length; i++)
                    palette[i] = parseState(structure.palette[i-1]);
                var reads = new ArrayList<ChaosStructure.Section>();
                var writes = new ArrayList<ChaosStructure.Section>();
                for (ChaosStructure.Section section : structure.sections) {
                    if (section.stage() == ChaosStructure.CLEARANCE) {
                        if (!orbital()) reads.add(section);
                    }
                    else if (requestedStage == 0 || requestedStage == section.stage()) {
                        if (!orbital()) reads.add(section);
                        writes.add(section);
                    }
                }
                readPlan = List.copyOf(reads);
                writePlan = List.copyOf(writes);
                return true;
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException | CompletionException failure) {
                finish(Component.translatable(TEXT+"archive", failure.getMessage()));
                return false;
            }
        }

        void work(ServerLevel level) {
            ServerPlayer player = operator == null ? null : level.getServer().getPlayerList().getPlayer(operator);
            if (operator != null && (player == null || player.serverLevel() != level
                    || player.isSpectator() || (!verifyOnly && !player.getAbilities().mayBuild))) {
                disposeScan(level);
                paused = true;
                setDirty();
                return;
            }
            if (!inside(level, origin, SIZES.get(size), orbital() ? ORBITAL_HEIGHT : SIZES.get(size))) {
                disposeScan(level);
                finish(Component.translatable(TEXT+"border_changed"));
                return;
            }
            if (orbital() && phase == Phase.VERIFYING) {
                verifyOrbital(level, player);
                return;
            }
            if (!prepare()) return;
            var ae = useAe && player != null ? terminalMaterials(player) : null;
            boolean placing = phase == Phase.PLACING;
            List<ChaosStructure.Section> plan = placing ? writePlan : readPlan;
            int budget = placing ? WRITE_BUDGET : READ_BUDGET;
            int remainingPlacements = placing && player != null && !player.isCreative() ? 128 : WRITE_BUDGET;
            int groups = SECTION_LIMIT;
            for (; budget > 0 && remainingPlacements > 0 && groups > 0 && group < plan.size(); groups--) {
                ChaosStructure.Section section = plan.get(group);
                while (budget > 0 && remainingPlacements > 0 && cell < section.entries().length) {
                    int entry = section.entries()[cell];
                    BlockPos position = ChaosStructure.position(origin, section, entry, orientation);
                    if (!level.hasChunkAt(position)) {
                        if (player != null) {
                            level.getChunkSource().addRegionTicket(TERMINAL_CHUNK, new ChunkPos(position), 1, origin);
                            if (waiting == null || !new ChunkPos(waiting).equals(new ChunkPos(position))) {
                                player.displayClientMessage(Component.translatable(TEXT+"waiting", position.toShortString()), true);
                            }
                        }
                        waiting = position;
                        return;
                    }
                    waiting = null;
                    int material = ChaosStructure.Section.material(entry);
                    BlockState actual = level.getBlockState(position);
                    if (placing) {
                        if (actual.isAir()) {
                            if (!place(level, position, palette[material].blockState().rotate(orientation.rotation()), player, ae)) {
                                return;
                            }
                            placed++;
                            remainingPlacements--;
                        }
                    } else if (!matches(actual, material)) {
                        finish(mismatch(position, entry));
                        return;
                    }
                    visited++;
                    cell++;
                    budget--;
                }
                if (cell == section.entries().length) {
                    group++;
                    cell = 0;
                }
            }
            if (group == plan.size()) {
                if (orbital()) {
                    if (requestedStage == 0) {
                        visited = 0;
                        resetCursor(Phase.VERIFYING);
                        setDirty();
                    } else {
                        finish(Component.translatable(ORBITAL_TEXT+"placement_complete", requestedStage, placed));
                    }
                } else if (placing) {
                    resetCursor(Phase.VERIFYING);
                } else {
                    legacyCertified = requestedStage == 0;
                    finish(Component.translatable(TEXT+"verified", requestedStage, placed));
                }
            }
        }

        private List<ChunkPos> orbitalChunks() {
            if (orbitalChunks == null) orbitalChunks = orbitalStructure(layout()).requiredChunks(origin, orientation);
            return orbitalChunks;
        }

        private boolean loadOrbitalChunks(ServerLevel level) {
            long gameTick = level.getGameTime();
            boolean refresh = gameTick >= refreshTicketsAt;
            if (refresh) refreshTicketsAt = gameTick + 20;
            waiting = null;
            for (var chunk : orbitalChunks()) {
                if (refresh) level.getChunkSource().addRegionTicket(TERMINAL_CHUNK, chunk, 1, origin);
                if (waiting == null && !level.getChunkSource().hasChunk(chunk.x, chunk.z)) {
                    waiting = new BlockPos(chunk.getMinBlockX(), origin.getY(), chunk.getMinBlockZ());
                }
            }
            return waiting == null;
        }

        private void verifyOrbital(ServerLevel level, ServerPlayer player) {
            var controllerPos = controller();
            if (player != null && !loadOrbitalChunks(level)) return;
            if (!level.hasChunkAt(controllerPos)) {
                waiting = controllerPos;
                return;
            }
            var machine = orbitalController(level, controllerPos);
            if (machine == null) {
                disposeScan(level);
                finish(Component.translatable(ORBITAL_TEXT+"state.unformed"));
                return;
            }
            if (scan == null || scan.lastController != machine) {
                if (scan != null) scan.close(level);
                machine.stopAutomaticScan(level);
                scan = new OrbitalStructureScan(level, machine, layout(), orientation);
            }
            var result = machine.advanceScan(level, scan, READ_BUDGET);
            waiting = scan.waiting();
            visited = scan.visited();
            if (result == OrbitalStructureScan.Result.PASSED || result == OrbitalStructureScan.Result.FAILED) {
                var message = result == OrbitalStructureScan.Result.FAILED ? scan.error.getErrorInfo()
                        : Component.translatable(verifyOnly ? TEXT+"verified" : ORBITAL_TEXT+"placement_complete", 0, placed);
                disposeScan(level);
                finish(message);
            }
        }

        private void disposeScan(ServerLevel level) {
            if (scan != null) {
                scan.close(level);
                scan = null;
            }
            if (refreshTicketsAt >= 0) {
                for (var chunk : orbitalChunks()) {
                    level.getChunkSource().removeRegionTicket(TERMINAL_CHUNK, chunk, 1, origin);
                }
                refreshTicketsAt = -1;
            }
        }

        private boolean place(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player,
                              ShanhaiTerminalAeBinding.Context ae) {
            int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            if (player == null) {
                if (level.setBlock(pos, state, flags)) {
                    ChaosConstruction.queue(level, pos);
                    return true;
                }
                finish(Component.translatable(ORBITAL_TEXT+"build_denied", pos.toShortString()));
                return false;
            }
            ItemStack wanted = new ItemStack(state.getBlock());
            if (!MachineEditAccess.allowed(player, pos) || !player.mayUseItemAt(pos, Direction.UP, wanted)) {
                finish(Component.translatable(ORBITAL_TEXT+"build_denied", pos.toShortString()));
                return false;
            }
            ItemStack paid = ItemStack.EMPTY;
            if (!player.isCreative()) {
                paid = MATERIALS.takeOne(player, ae, wanted);
                if (paid.isEmpty()) {
                    finish(Component.translatable(ORBITAL_TEXT+"build_material", wanted.getHoverName(), pos.toShortString()));
                    return false;
                }
            }
            var snapshot = net.minecraftforge.common.util.BlockSnapshot.create(level.dimension(), level, pos, flags);
            if (level.setBlock(pos, state, flags)) {
                if (!net.minecraftforge.event.ForgeEventFactory.onBlockPlace(player, snapshot, Direction.UP)) return true;
                snapshot.restore(true, false);
            }
            if (!paid.isEmpty() && !MATERIALS.refund(player, ae, paid)) player.drop(paid, false);
            finish(Component.translatable(ORBITAL_TEXT+"build_denied", pos.toShortString()));
            return false;
        }

        private ShanhaiTerminalAeBinding.Context terminalMaterials(ServerPlayer player) {
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack terminal = player.getItemInHand(hand);
                if (terminal.is(DShanhaiItems.ULTIMATE_TERMINAL.get()) && ShanhaiUltimateTerminalConfig.isAeMode(terminal)) {
                    return ShanhaiTerminalAeBinding.resolve(player, terminal);
                }
            }
            return null;
        }

        private Component mismatch(BlockPos position, int entry) {
            int material = ChaosStructure.Section.material(entry);
            return Component.translatable(TEXT+"mismatch", structure.parts[ChaosStructure.Section.part(entry)],
                    position.toShortString(), material == 0 ? "minecraft:air" : structure.palette[material-1]);
        }

        private Component reportedOrbitalState(ServerLevel level) {
            if (!isOrbitalFormed(level, controller())) {
                return Component.translatable(ORBITAL_TEXT+"state.unformed");
            }
            return switch (orbit.getState()) {
                case UNFORMED, FAULT -> Component.translatable(ORBITAL_TEXT+"state.formed");
                default -> operationalState(orbit);
            };
        }

        private boolean matches(BlockState actual, int material) {
            return material == 0 ? actual.isAir() : ChaosConstruction.matches(actual, palette[material], orientation);
        }

        private void finish(Component result) {
            active = false;
            waiting = null;
            detail = result;
            setDirty();
        }

        void toggle(ServerLevel level) {
            orbit.toggle(level.getGameTime());
            controlRevision++;
            // A command invalidates the last work receipt immediately. Do not advance or re-date a paid sample.
            publish(level, controller(), layout().topology().availability(level, origin, orientation), true);
        }

        void operate(ServerLevel level) {
            var topology = layout().topology();
            var controller = controller();
            var machine = orbitalController(level, controller);
            boolean formed = machine != null && machine.isFormed();
            boolean loaded = formed && machine.checkPattern() && orbitalChunks().stream()
                    .allMatch(chunk -> level.getChunkSource().hasChunk(chunk.x, chunk.z));
            var available = formed ? topology.availability(level, origin, orientation) : OrbitalTopology.Availability.NONE;
            // A loaded chunk alone cannot certify an extractor, switch or capture/decomposer pair.
            loaded &= topology.complete(available);
            long gameTick = level.getGameTime();
            orbitalFault = OrbitalFault.observe(orbitalFault, formed || active ? null : machine, gameTick, level::hasChunkAt);
            var previousState = orbit.getState();
            boolean priorEnabled=orbit.getEnabled();
            int perExtractor = OrbitalServerConfig.ENERGY_PER_EXTRACTOR.get();
            int perWorker = OrbitalServerConfig.BRANCHES_PER_SAMPLE.get();
            boolean rechecking = everCertified && !formed && orbitalFault == null;
            Integer dysonRoutes = null;
            if (!layout().rift()) {
                dysonRoutes = loaded && orbit.getEnabled() && orbit.getStep() >= 3
                        ? OrbitalDysonNetwork.available(level, origin, available.shell(), available.nodes()) : 0;
            }
            boolean first = orbit.advanceInstalled(gameTick, formed, loaded, orbitalFault != null,
                    topology.matrices, universeSeed, available.extractors(), available.clusters(),
                    perExtractor, perWorker, rechecking, dysonRoutes);
            if(priorEnabled!=orbit.getEnabled()) controlRevision++;
            if (ChaosSkyObservation.ENABLED && loaded && orbit.getComputing()) observeSkyComputation(gameTick);
            if (orbit.getEnabled() || orbit.getThroughput() != 0 || previousState != orbit.getState()) setDirty();
            if (first) {
                var message = Component.translatable(ORBITAL_TEXT+"first_sync");
                level.players().stream().filter(player -> player.blockPosition().distSqr(controller) <= 64*64)
                        .forEach(player -> player.displayClientMessage(message, false));
            }
            lastSampleTick = gameTick;
            publish(level, controller, available, formed);
        }

        private void publish(ServerLevel level, BlockPos controller, OrbitalTopology.Availability available, boolean formed) {
            lastTelemetry = telemetry(available, formed, orbitalFault);
            if (level.hasChunkAt(controller) && level.getBlockEntity(controller) instanceof OrbitalControllerBlockEntity entity) {
                entity.publish(lastTelemetry);
            }
        }

        private long firstComputeTick() {
            return skyState != null && skyState.getInt("version") == ChaosSkyPlan.VERSION
                    && skyState.contains("firstComputed", Tag.TAG_LONG) ? skyState.getLong("firstComputed") : -1;
        }

        private void observeSkyComputation(long tick) {
            if (skyState == null) {
                skyState = new CompoundTag();
                skyState.putInt("version", ChaosSkyPlan.VERSION);
            }
            if (skyState.getInt("version") == ChaosSkyPlan.VERSION && firstComputeTick() < 0) {
                skyState.putLong("firstComputed", tick);
                setDirty();
            }
        }

        boolean withinEffects(BlockPos player) {
            long x = Math.max(0L, Math.abs((long) player.getX() - origin.getX()) - 128);
            long y = Math.max(0L, Math.abs((long) player.getY() - origin.getY()) - 112);
            long z = Math.max(0L, Math.abs((long) player.getZ() - origin.getZ()) - 128);
            return x * x + y * y + z * z <= EFFECT_TRACKING_RANGE * EFFECT_TRACKING_RANGE;
        }

        private int operationPhase = -1;

        int operationPhase() {
            if (operationPhase < 0) operationPhase = Math.floorMod(it.unimi.dsi.fastutil.HashCommon.mix(origin.asLong()), OrbitalComputation.WINDOW_TICKS);
            return operationPhase;
        }

        boolean materialsRunning(ServerLevel level) {
            return orbit.getEnabled() && orbit.getOperational()
                    && isOrbitalFormed(level, controller());
        }

        CompoundTag telemetry(OrbitalTopology.Availability available, boolean formed, OrbitalFault fault) {
            var tag = new CompoundTag();
            tag.putLong("origin", origin.asLong());
            tag.putString("layout", size);
            orientation.write(tag);
            tag.putLong("seed", universeSeed);
            tag.putString("state", orbit.getState().name().toLowerCase(java.util.Locale.ROOT));
            tag.putBoolean("formed", formed);
            tag.putInt("load", orbit.getLoad());
            tag.putInt("pending", orbit.getPending());
            tag.putLong("completed", orbit.getCompleted());
            tag.putInt("lastPaths", orbit.getLastPaths());
            tag.putInt("extracted", orbit.getExtracted());
            if (layout() == OrbitalLayout.LEGACY) {
                tag.putInt("dysonAvailable", orbit.getDysonRouteMask());
                tag.putInt("dysonActive", orbit.getDysonActiveMask());
                tag.putInt("dysonDelivered", orbit.getDysonQuanta());
                tag.putInt("dysonSpent", orbit.getDysonSpent());
            } else {
                tag.putInt("fieldSpent", orbit.getFieldSpent());
            }
            tag.putInt("throughput", orbit.getThroughput());
            tag.putInt("stage", orbit.getStep());
            tag.put("drives", orbit.getDrives().save());
            tag.putLong("stateSince", orbit.getStateSince());
            tag.putLong("stageSince", orbit.getStageSince());
            tag.putLong("startupSince", orbit.getStartupSince());
            tag.putBoolean("certifiedBefore", everCertified);
            tag.putBoolean("energized", orbit.getEnergized());
            tag.putBoolean("computing", orbit.getComputing());
            // Visual/audio activity is a recent server fact, not a clock renewed by client polling.
            // Only advancing windows carry this scalar; idle sites keep the existing delta suppression.
            if (orbit.getComputing()) tag.putLong("workSampleTick", lastSampleTick);
            tag.putBoolean("operational", orbit.getOperational());
            tag.putInt("branchesProcessed", orbit.getBranchesProcessed());
            orbit.writeDispatch(tag);
            tag.putInt("extractorMask", available.extractors());
            tag.putInt("nodeMask", available.nodes());
            if (layout() == OrbitalLayout.LEGACY) tag.putInt("shellMask", available.shell());
            tag.putInt("clusterMask", available.clusters());
            tag.putInt("ringMask", available.rings());
            tag.putInt("captureMask", available.capture());
            int workingCapture = orbit.getCaptureWorkingMask() & available.capture();
            tag.putInt("captureWorkingMask", workingCapture);
            tag.putInt("captureQueuedMask", orbit.getCaptureQueuedMask() & available.capture());
            tag.putBoolean("materialWorking", workingCapture != 0);
            if (fault != null) {
                tag.putLong("faultPos", fault.position.asLong());
                tag.putString("fault", Component.Serializer.toJson(fault.message));
            }
            return tag;
        }

        void queue(BlockPos position) {
            if (!legacyCertified || structure == null) return;
            int x = position.getX()-origin.getX(), y = position.getY()-origin.getY(), z = position.getZ()-origin.getZ();
            var sections = structure.index.get(new ChaosStructure.SectionKey(x>>4,y>>4,z>>4));
            if (sections == null) return;
            int local = (y&15)<<8 | (z&15)<<4 | (x&15);
            for (var section : sections) {
                int index = findEntry(section, local);
                if (index >= 0) {
                    changes.put(position.immutable(), (long) section.entries()[index]);
                    return;
                }
            }
        }

        void checkChanges(ServerLevel level) {
            var iterator = changes.entrySet().iterator();
            int remaining = READ_BUDGET;
            while (iterator.hasNext() && remaining-- > 0) {
                var change = iterator.next();
                var position = change.getKey();
                int entry = change.getValue().intValue();
                if (!level.hasChunkAt(position)) continue;
                iterator.remove();
                if (!matches(level.getBlockState(position), ChaosStructure.Section.material(entry))) {
                    legacyCertified = false;
                    mode = "dormant";
                    detail = mismatch(position, entry);
                    changes.clear();
                    setDirty();
                    return;
                }
            }
        }

        void pulse(ServerLevel level) {
            long elapsed = Math.max(0, level.getGameTime()-animationStart);
            int radius = structure.radius;
            int travel = radius-8;
            boolean toward = mode.equals("converging");
            int step = (int) ((elapsed*2) % travel);
            int d = toward ? travel-step : 8+step;
            var color = toward ? new Vector3f(0.95f,0.78f,0.42f) : mode.equals("unstable")
                    ? new Vector3f(0.85f,0.43f,0.35f) : new Vector3f(0.45f,0.82f,0.97f);
            var particle = new DustParticleOptions(color, mode.equals("deep") ? 1.6f : 1.25f);
            for (int axis = 0; axis < 3; axis++) {
                for (int side : new int[]{-1,1}) {
                    if (mode.equals("unstable") && (axis + elapsed/20)%2 == 0) continue;
                    if (mode.equals("initializing") && elapsed/10 < axis*3) continue;
                    BlockPos point = switch (axis) {
                        case 0 -> origin.offset(side*d,-1,1);
                        case 1 -> origin.offset(0,side*d,0);
                        default -> origin.offset(1,-1,side*d);
                    };
                    emit(level, particle, point);
                }
            }
            // The horizontal inspection gallery shares the transfer line near the core.
            int galleryStep = (int) (elapsed/10%7);
            int galleryX = toward ? 22-galleryStep : 16+galleryStep;
            for (int trail = 0; trail < 3; trail++) {
                emit(level, particle, origin.offset(galleryX+(toward ? trail : -trail), -1, 1));
            }
        }

        private static void emit(ServerLevel level, DustParticleOptions particle, BlockPos point) {
            if (level.hasChunkAt(point) && level.getBlockState(point).isAir())
                level.sendParticles(particle, point.getX()+0.5, point.getY()+0.5, point.getZ()+0.5,
                        3, .12, .10, .12, 0);
        }
    }
}
