package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EngineeringRecognitionTest {
    @Test
    void documentsUseRecordedStageTimeAndStayWithTheInstallationThatEarnedThem() {
        var site = UUID.randomUUID();
        var otherSite = UUID.randomUUID();
        var promotions = new CompoundTag();
        var finalStage = new CompoundTag();
        var omega = new CompoundTag();
        EngineeringRecognition.markPromotion(finalStage, 13, site, 0);
        EngineeringRecognition.markPromotion(omega, 14, otherSite, 800);
        promotions.put("13", finalStage);
        promotions.put("14", omega);

        assertEquals(List.of(new EngineeringRecognition.Milestone(EngineeringRecognition.Event.FINAL_STAGE, 0)),
                EngineeringRecognition.milestones(EngineeringRecognition.archive(promotions, site)));
        assertEquals(List.of(new EngineeringRecognition.Milestone(EngineeringRecognition.Event.OMEGA, 800)),
                EngineeringRecognition.milestones(EngineeringRecognition.archive(promotions, otherSite)));
        assertTrue(EngineeringRecognition.archive(promotions, UUID.randomUUID()).isEmpty());
    }

    @Test
    void ordinaryAdvancementAndOldReceiptsDoNotCreateDatedDocuments() {
        var site = UUID.randomUUID();
        var promotions = new CompoundTag();
        var ordinary = new CompoundTag();
        var oldOmega = new CompoundTag();
        oldOmega.putInt("stage", 14);
        EngineeringRecognition.markPromotion(ordinary, 12, site, 10);
        promotions.put("12", ordinary);
        promotions.put("14", oldOmega);

        assertTrue(ordinary.isEmpty());
        assertTrue(EngineeringRecognition.milestones(EngineeringRecognition.archive(promotions, site)).isEmpty());
    }
}
