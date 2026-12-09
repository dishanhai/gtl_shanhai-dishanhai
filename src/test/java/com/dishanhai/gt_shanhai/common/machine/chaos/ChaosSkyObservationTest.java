package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;
import static com.dishanhai.gt_shanhai.common.machine.chaos.ChaosSkyTestFixture.*;
import static org.junit.jupiter.api.Assertions.*;

class ChaosSkyObservationTest {
    @Test void bothViewerHalvesAndSiteArePartOfTheSealedWorkingLayout() {
        var a = plan(A, EPOCH + 120);
        var b = plan(B, EPOCH + 120);
        assertArrayEquals(a.encode(), plan(UUID.fromString(A.toString()), EPOCH + 120).encode());
        assertNotEquals(a.seed(), b.seed());
        assertNotEquals(a.pose(0), b.pose(0));
        var high = new UUID(A.getMostSignificantBits() ^ (1L << 57), A.getLeastSignificantBits());
        var low = new UUID(A.getMostSignificantBits(), A.getLeastSignificantBits() ^ (1L << 57));
        assertNotEquals(a.seed(), plan(high, EPOCH + 120).seed());
        assertNotEquals(a.seed(), plan(low, EPOCH + 120).seed());
        var personal = ChaosSkyPlan.personalUniverse(UNIVERSE, A);
        assertNotEquals(a.seed(), ChaosSkyPlan.layoutSeed(personal, SITE + 1, ChaosSkyPlan.fnv(DIMENSION)));
        assertNotEquals(a.seed(), ChaosSkyPlan.layoutSeed(personal, SITE, ChaosSkyPlan.fnv("minecraft:the_end")));
    }

    @Test void personalEpochSurvivesPlayerDataReopenAndDoesNotContainAnIdentifier() {
        CompoundTag a = new CompoundTag(), b = new CompoundTag();
        a.putString("unrelated", "preserved");
        String key = HexFormat.of().toHexDigits(plan(A, -1).seed());
        assertEquals(EPOCH, ChaosSkyObservation.observationEpoch(a, key, EPOCH));
        var reopened = a.copy();
        assertEquals(EPOCH, ChaosSkyObservation.observationEpoch(reopened, key, EPOCH + 800));
        assertEquals(EPOCH + 650, ChaosSkyObservation.observationEpoch(b, key, EPOCH + 650));
        assertEquals("preserved", reopened.getString("unrelated"));
        assertFalse(reopened.toString().contains(A.toString()));
        assertEquals(EPOCH - 10, ChaosSkyObservation.observationEpoch(reopened, key, EPOCH - 10));
    }

    @Test void clockBookCapsPersistedVisitsWithoutEvictingTheNewestSite() {
        var book = new CompoundTag();
        for (int i=0;i<300;i++) ChaosSkyObservation.observationEpoch(book, "test"+i, i);
        var values = book.getCompound("gt_shanhai:chaos_sky_observed_v1");
        assertEquals(256, values.size());
        assertFalse(values.contains("test0"));
        assertEquals(299, ChaosSkyObservation.observationEpoch(book,"test299",800));
    }

    @Test void knownRealFirstComputeAffectsScheduleOnly() {
        var before=plan(A,-1);
        var after=plan(A,EPOCH);
        assertEquals(before.seed(), after.seed());
        assertEquals(before.survey(), after.survey());
        assertTrue(after.acquire() < before.acquire());
        assertTrue(after.deep() < before.deep());
        for(int i=0;i<5;i++) assertEquals(before.pose(i),after.pose(i));
        assertEquals(0,after.roster(EPOCH));
        assertFalse(Arrays.equals(before.encode(),after.encode()));
    }
}
