package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.List;
import java.util.UUID;

/** Presents an observed milestone. Callers own the evidence that an event occurred. */
public final class EngineeringRecognition {
    private static final String TEXT = "gt_shanhai.engineering.recognition.";
    static final String SYNC_GROUP = "evolutionRecognition";
    private static final List<Integer> ARCHIVED_STAGES = List.of(14, 13);

    public record Milestone(Event event, long gameTick) {}

    public enum Event {
        INDUCTION("induction", "group", "knowledge"),
        TRAINING_COMPLETE("training_complete", "heavy_industries", "labor"),
        FIELD_PRACTICE("field_practice", "stellar_project", "labor"),
        CERTIFICATION("certification", "heavy_industries", "technology"),
        RESEARCH("research", "stellar_project", "knowledge"),
        ALL_FINITE_RESEARCH("all_finite_research", "stellar_project", "knowledge"),
        EXPERIMENT("experiment", "stellar_project", "knowledge"),
        PROJECT_PROGRESS("project_progress", "stellar_project", "labor"),
        PROJECT_COMPLETE("project_complete", "stellar_project", "labor"),
        PROJECT_PAUSED("project_paused", "stellar_project", "time"),
        PROJECT_RESUMED("project_resumed", "stellar_project", "time"),
        WORK_PAUSED("work_paused", "stellar_project", "time"),
        WORK_RESUMED("work_resumed", "stellar_project", "time"),
        CERTIFICATION_RETRY("certification_retry", "heavy_industries", "failure"),
        FINAL_STAGE("final_stage", "stellar_project", "labor"),
        OMEGA("omega", "stellar_project", "future"),
        PRACTICE_RESUMED("practice_resumed", "heavy_industries", "failure"),
        GUIXU_LINK("guixu_link", "fantasia_guixu", "technology"),
        NEXUS_RETURN("nexus_return", "group", "knowledge", "farewell.medium"),
        EXPLORATION_ENDED("exploration_ended", "group", "freedom", "farewell.short");

        private final String id;
        private final String issuer;
        private final String chapter;
        private final String messageKey;

        Event(String id, String issuer, String chapter) {
            this(id, issuer, chapter, null);
        }

        Event(String id, String issuer, String chapter, String message) {
            this.id = id;
            this.issuer = issuer;
            this.chapter = chapter;
            this.messageKey = message == null ? TEXT + id + ".thanks" : "gt_shanhai.humanistic.message." + message;
        }

        String chapter() { return chapter; }
    }

    private EngineeringRecognition() {}

    public static Component inline(Event event) {
        return Component.translatable(event.messageKey);
    }

    public static boolean isInline(Component message) {
        return message != null && message.getContents() instanceof TranslatableContents contents
                && contents.getKey().startsWith(TEXT) && contents.getKey().endsWith(".thanks");
    }

    public static List<Component> lines(Event event, Object... arguments) {
        return List.of(
                Component.translatable(TEXT + event.id + ".state", arguments),
                inline(event),
                Component.translatable(TEXT + "signature." + event.issuer));
    }

    static Event promotion(int stage) {
        return switch (stage) {
            case 13 -> Event.FINAL_STAGE;
            case 14 -> Event.OMEGA;
            default -> null;
        };
    }

    static void markPromotion(CompoundTag receipt, int stage, UUID site, long gameTick) {
        if (promotion(stage) == null) return;
        receipt.putUUID("recognitionSite", site);
        receipt.putLong("recognitionTick", gameTick);
    }

    static CompoundTag archive(CompoundTag promotions, UUID site) {
        var archive = new CompoundTag();
        for (int stage : ARCHIVED_STAGES) {
            String key = Integer.toString(stage);
            var receipt = promotions.getCompound(key);
            if (receipt.contains("recognitionTick", Tag.TAG_LONG) && receipt.hasUUID("recognitionSite")
                    && site.equals(receipt.getUUID("recognitionSite"))) {
                archive.putLong(key, receipt.getLong("recognitionTick"));
            }
        }
        return archive;
    }

    static List<Milestone> milestones(CompoundTag archive) {
        return ARCHIVED_STAGES.stream().filter(stage -> archive.contains(stage.toString(), Tag.TAG_LONG))
                .map(stage -> new Milestone(promotion(stage), archive.getLong(stage.toString()))).toList();
    }

    static Component archiveTitle() {
        return Component.translatable(TEXT + "archive.title");
    }

    static Component archiveTime(long gameTick) {
        return Component.translatable(TEXT + "archive.tick", gameTick);
    }
}
