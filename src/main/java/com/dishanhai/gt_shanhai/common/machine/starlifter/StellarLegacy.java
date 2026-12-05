package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.common.culture.CultureEvents;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.config.StellarLegacyServerConfig;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
final class StellarLegacy {
    static final String TEXT = "gt_shanhai.stellar_legacy.";
    private static final int RADIUS = 150;
    private static final ResourceLocation VILLAGER = new ResourceLocation("minecraft", "villager");
    private static final List<ResourceLocation> FUMOS = List.of(new ResourceLocation("sh_common_lib", "dishanhai_fumo"),
            new ResourceLocation("sh_common_lib", "beibeipuo_fumo"), new ResourceLocation(GTDishanhaiMod.MOD_ID, "dgyjh02804_fumo"));
    private static final Map<MinecraftServer, StellarLegacySchedule> SCHEDULERS = new HashMap<>();
    private static final Map<MinecraftServer, Map<GlobalPos, UUID>> CONTROLLERS = new HashMap<>();

    private record Source(ResourceLocation id, GlobalPos position, UUID entity) {}

    private StellarLegacy() {}

    static void observe(ServerLevel level, StarLifterControllerMachine machine) {
        var server = level.getServer();
        var site = machine.evolution().site(level);
        if (site == null || !machine.ownsEvolution(site.owner) || !machine.isStructureAvailable()) return;
        var record = StellarEvolutionSavedData.get(server).legacy(site.owner);
        if (record == null || !record.claimed()) {
            CONTROLLERS.computeIfAbsent(server, ignored -> new HashMap<>()).put(machine.evolution().position(level), site.owner);
        }
    }

    static void untrack(ServerLevel level, StarLifterControllerMachine machine) {
        var controllers = CONTROLLERS.get(level.getServer());
        if (controllers != null) controllers.remove(machine.evolution().position(level));
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !StellarEvolutionSavedData.canMutate()) return;
        var server = event.getServer();
        var controllers = CONTROLLERS.get(server);
        var rules = StellarEvolutionConfig.current();
        if (controllers == null || controllers.isEmpty() || rules == null) return;
        var scheduler = SCHEDULERS.computeIfAbsent(server, ignored -> new StellarLegacySchedule());
        long now = server.overworld().getGameTime();
        if (now % 20 == 0) controllers.forEach((address, owner) -> {
            var player = server.getPlayerList().getPlayer(owner);
            if (player != null && player.isAlive() && player.serverLevel().dimension().equals(address.dimension())
                    && player.distanceToSqr(Vec3.atCenterOf(address.pos())) <= 64) scheduler.offer(owner, address, now);
        });
        int chance = StellarLegacyServerConfig.CHANCE_PER_MILLION.get();
        scheduler.drain(now, StellarLegacyServerConfig.INTERVAL_SECONDS.get() * 20L, (owner, addresses) ->
                attempt(server, rules, owner, addresses, now, chance));
    }

    private static StellarLegacySchedule.Outcome attempt(MinecraftServer server, StellarEvolutionRules rules, UUID owner,
            java.util.Set<GlobalPos> addresses, long now, int chance) {
        var player = server.getPlayerList().getPlayer(owner);
        if (player == null || !player.isAlive()) return StellarLegacySchedule.Outcome.INELIGIBLE;
        var machines = new ArrayList<StarLifterControllerMachine>();
        var level = player.serverLevel();
        for (var address : addresses) {
            var pos = address.pos();
            if (!address.dimension().equals(level.dimension())) continue;
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk != null && MetaMachine.getMachine(chunk, pos) instanceof StarLifterControllerMachine machine
                    && machine.canUseTerminal(player) && machine.isStructureAvailable()) {
                var site = machine.evolution().site(level);
                if (site != null && site.owner.equals(owner) && machine.ownsEvolution(owner)) machines.add(machine);
            }
        }
        if (machines.isEmpty()) return StellarLegacySchedule.Outcome.INELIGIBLE;
        var saved = StellarEvolutionSavedData.get(server);
        var record = saved.legacy(owner);
        if (record != null) {
            if (!record.claimed() && saved.finishLegacy(server, owner)) celebrate(player, saved.legacy(owner));
            if (saved.legacy(owner).claimed()) CONTROLLERS.get(server).values().removeIf(owner::equals);
            return StellarLegacySchedule.Outcome.CHECKED;
        }
        var progress = saved.progress(owner);
        if (progress == null || !StellarLegacyReward.hasBenefit(rules, progress)) return StellarLegacySchedule.Outcome.INELIGIBLE;
        var rng = level.getRandom();
        if (rng.nextInt(StellarLegacyReward.TOTAL_WEIGHT) >= chance) return StellarLegacySchedule.Outcome.CHECKED;
        var choices = new LinkedHashMap<Source, StarLifterControllerMachine>();
        for (var machine : machines) {
            for (var source : nearby(level, machine.getPos())) choices.putIfAbsent(source, machine);
        }
        if (choices.isEmpty()) return StellarLegacySchedule.Outcome.SEARCHED;
        var choice = new ArrayList<>(choices.entrySet()).get(rng.nextInt(choices.size()));
        var tier = StellarLegacyReward.Tier.at(rng.nextInt(StellarLegacyReward.TOTAL_WEIGHT));
        var grant = StellarLegacyReward.plan(tier, rules, progress, new java.util.Random(rng.nextLong()));
        if (grant.benefits(progress.stage())) {
            int last = rules.stages().size() - 1;
            var awarded = new StellarLegacyRecord(owner, UUID.randomUUID(), choice.getKey().id(), choice.getKey().position(),
                    choice.getValue().evolution().position(level), owner, tier, progress.stage(),
                    rules.stages().get(Math.min(progress.stage(), last)).parallel(),
                    rules.stages().get(Math.min(grant.stage(), last)).parallel(), grant, now, rng.nextInt(3), false);
            if (saved.claimLegacy(server, awarded)) {
                CONTROLLERS.get(server).values().removeIf(owner::equals);
                celebrate(player, awarded.committed());
            }
        }
        return StellarLegacySchedule.Outcome.SEARCHED;
    }

    static boolean within(Vec3 center, Vec3 source) {
        return center.distanceToSqr(source) <= (long) RADIUS * RADIUS;
    }

    private static List<Source> nearby(ServerLevel level, BlockPos pos) {
        var center = Vec3.atCenterOf(pos);
        var result = new ArrayList<Source>();
        var box = new AABB(pos).inflate(RADIUS);
        for (var villager : level.getEntities(EntityType.VILLAGER, box, entity -> entity.isAlive() && within(center, entity.position()))) {
            result.add(new Source(VILLAGER, GlobalPos.of(level.dimension(), villager.blockPosition()), villager.getUUID()));
        }
        var registeredFumos = new HashMap<Block, ResourceLocation>();
        var plainFumos = new HashMap<Block, ResourceLocation>();
        for (var id : FUMOS) {
            BuiltInRegistries.ENTITY_TYPE.getOptional(id).ifPresent(type -> {
                for (var entity : level.getEntities(type, box, candidate -> candidate.isAlive() && within(center, candidate.position()))) {
                    result.add(new Source(id, GlobalPos.of(level.dimension(), entity.blockPosition()), entity.getUUID()));
                }
            });
            BuiltInRegistries.BLOCK.getOptional(id).ifPresent(block -> {
                (block instanceof EntityBlock ? registeredFumos : plainFumos).put(block, id);
            });
        }
        for (int cx = (pos.getX() - RADIUS) >> 4; cx <= (pos.getX() + RADIUS) >> 4; cx++) {
            for (int cz = (pos.getZ() - RADIUS) >> 4; cz <= (pos.getZ() + RADIUS) >> 4; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                if (!registeredFumos.isEmpty()) {
                    for (var blockPos : chunk.getBlockEntitiesPos()) {
                        if (!within(center, Vec3.atCenterOf(blockPos))) continue;
                        var id = registeredFumos.get(chunk.getBlockState(blockPos).getBlock());
                        if (id != null) result.add(new Source(id, GlobalPos.of(level.dimension(), blockPos.immutable()), null));
                    }
                }
                if (plainFumos.isEmpty()) continue;
                for (int index = 0; index < chunk.getSectionsCount(); index++) {
                    int originY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
                    if (originY > pos.getY() + RADIUS || originY + 15 < pos.getY() - RADIUS) continue;
                    var section = chunk.getSection(index);
                    if (!section.maybeHas(state -> plainFumos.containsKey(state.getBlock()))) continue;
                    for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                        var id = plainFumos.get(section.getBlockState(x, y, z).getBlock());
                        if (id == null) continue;
                        var target = new BlockPos((cx << 4) + x, originY + y, (cz << 4) + z);
                        if (within(center, Vec3.atCenterOf(target))) {
                            result.add(new Source(id, GlobalPos.of(level.dimension(), target), null));
                        }
                    }
                }
            }
        }
        return result;
    }

    static Component dialogue(StellarLegacyRecord record) {
        var variant = switch (record.tier()) {
            case ORDINARY, ADVANCED -> Integer.toString(record.dialogue());
            case ASCENSION -> "omega";
            default -> "high";
        };
        return Component.translatable(TEXT + "dialogue." + record.source().getPath() + "." + variant);
    }

    private static void celebrate(ServerPlayer player, StellarLegacyRecord record) {
        award(player, record);
        player.sendSystemMessage(Component.translatable(TEXT + "received", sourceName(record.source()), dialogue(record)));
        if (record.tier() == StellarLegacyReward.Tier.ASCENSION) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 65, 20));
            player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable(TEXT + "advancement.ascension")));
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(TEXT + "parallel_limit",
                    String.format(java.util.Locale.ROOT, "%,d", record.afterCap()))));
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.6f);
        }
        var device = record.controller().dimension().equals(player.serverLevel().dimension()) ? record.controller().pos() : null;
        CultureEvents.emit(player, "stellar_legacy", cultureTarget(record), device, cultureReceipt(record));
    }

    private static String cultureTarget(StellarLegacyRecord record) {
        return record.source().equals(VILLAGER) ? "villager" : "fumo";
    }

    private static Map<String, ?> cultureReceipt(StellarLegacyRecord record) {
        return Map.of("tier", record.tier().name().toLowerCase(java.util.Locale.ROOT), "source", record.source().toString(),
                "before_stage", record.previousStage(), "after_stage", record.grant().stage(),
                "before_cap", record.beforeCap(), "after_cap", record.afterCap(),
                "points", record.grant().points(), "unlocked", record.grant().technologies().size());
    }

    static Component sourceName(ResourceLocation id) {
        return Component.translatable(TEXT + "source." + id.getPath());
    }

    private static void award(ServerPlayer player, StellarLegacyRecord record) {
        grantAdvancement(player, "legacy");
        if (record.tier().ordinal() >= StellarLegacyReward.Tier.TRANSDIMENSIONAL.ordinal()) grantAdvancement(player, "unarchived");
        if (record.tier() == StellarLegacyReward.Tier.SINGULARITY) grantAdvancement(player, "beyond_singularity");
        if (record.tier() == StellarLegacyReward.Tier.ASCENSION) {
            grantAdvancement(player, "ascension");
            grantAdvancement(player, record.source().equals(VILLAGER) ? "hmm" : "fumo_wisdom");
        }
    }

    private static void grantAdvancement(ServerPlayer player, String id) {
        var node = player.serverLevel().getServer().getAdvancements().getAdvancement(
                new ResourceLocation(GTDishanhaiMod.MOD_ID, "stellar_legacy/" + id));
        if (node != null) player.getAdvancements().award(node, "legacy");
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!StellarEvolutionSavedData.canMutate()) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var server = player.serverLevel().getServer();
        var saved = StellarEvolutionSavedData.get(server);
        if (!saved.available()) return;
        var record = saved.legacy(player.getUUID());
        if (record == null) return;
        if (record.claimed()) {
            award(player, record);
            CultureEvents.restoreStellarLegacy(player, cultureTarget(record), record.controller().dimension().location(),
                    record.gameTime(), cultureReceipt(record));
        } else if (saved.finishLegacy(server, player.getUUID())) {
            celebrate(player, saved.legacy(player.getUUID()));
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var scheduler = SCHEDULERS.get(player.serverLevel().getServer());
        if (scheduler != null) scheduler.disconnect(player.getUUID());
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        SCHEDULERS.remove(event.getServer());
        CONTROLLERS.remove(event.getServer());
    }
}
