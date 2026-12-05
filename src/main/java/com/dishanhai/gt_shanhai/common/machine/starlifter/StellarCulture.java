package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.common.culture.CultureEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.math.BigInteger;
import java.util.Map;
import java.util.UUID;

final class StellarCulture {
    private StellarCulture() {}

    static void machine(ServerPlayer player, BlockPos device, String target, Map<String, ?> details) {
        CultureEvents.emit(player, "stellar_machine", target, device, details);
    }

    static ServerPlayer ownerNearby(ServerLevel level, StarLifterControllerMachine machine, UUID owner) {
        var player = level.getServer().getPlayerList().getPlayer(owner);
        return player != null && player.isAlive() && !player.isSpectator() && machine.canUseTerminal(player)
                ? player : null;
    }

    static void capture(ServerPlayer player, BlockPos device, StellarEvolutionSavedData.Star star, boolean reconstructed) {
        CultureEvents.emit(player, "stellar_capture", star.typeId(), device, Map.of(
                "star_type", star.typeId(), "reconstructed", reconstructed));
    }

    static void researchFailed(ServerPlayer player, String reason) {
        if (reason.equals("evolution.tree.points")) CultureEvents.emit(player, "stellar_research", "insufficient");
    }

    static boolean treeComplete(StellarEvolutionRules rules, StellarEvolutionProgress progress) {
        return progress.stage() == rules.stages().size() - 1
                && rules.technologies().entrySet().stream()
                        .allMatch(entry -> entry.getValue().growth() > 0 || progress.level(entry.getKey()) > 0);
    }

    static void researchCommitted(ServerPlayer player, BlockPos device, StellarEvolutionRules rules,
                                  StellarEvolutionProgress progress, BigInteger spentBefore, boolean treeCompleteBefore) {
        researchCommitted(player, device, spentBefore, progress.ledger().spent(), progress.stage(),
                !treeCompleteBefore && treeComplete(rules, progress));
    }

    static void researchCommitted(ServerPlayer player, BlockPos device, BigInteger spentBefore, BigInteger spent,
                                  int stage, boolean treeCompleted) {
        var cost = spent.subtract(spentBefore);
        if (cost.signum() > 0) {
            CultureEvents.emit(player, "stellar_research", "invested", device,
                    Map.of("spent", spent, "cost", cost, "stage", stage));
        }
        if (treeCompleted) {
            CultureEvents.emit(player, "stellar_research", "tree_complete", device, Map.of("stage", stage));
        }
    }

    static boolean allScansPassed(StellarEvolutionSavedData.Site site, StellarEvolutionRules rules) {
        var records = site.certifications.getCompound("Nodes");
        return rules.engineering().getNodes().values().stream()
                .filter(node -> node.getKind() == StellarEngineeringCertification.Kind.STRUCTURE_CERTIFICATION
                        || node.getKind() == StellarEngineeringCertification.Kind.SYSTEM_CERTIFICATION)
                .allMatch(node -> records.getCompound(node.getId()).contains("passed"));
    }

    static void certificationCommitted(ServerPlayer player, BlockPos device, StellarEvolutionSavedData.Site site,
                                       StellarEvolutionRules rules, String node, boolean passed, boolean allPassedBefore) {
        CultureEvents.emit(player, "stellar_certification", passed ? "passed" : "failed", device, Map.of("node", node));
        if (passed && !allPassedBefore && allScansPassed(site, rules)) {
            CultureEvents.emit(player, "stellar_certification", "all_passed", device, Map.of());
        }
    }
}
