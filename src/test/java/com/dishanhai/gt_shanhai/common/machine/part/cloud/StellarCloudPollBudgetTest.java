package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StellarCloudPollBudgetTest {
    private static final Path ROOT = Path.of("src/main/java/com/dishanhai/gt_shanhai/common/machine/part");

    @Test void contentAloneCannotProveLeaseOrSourceIdentity() {
        var first = new StellarCloudCatalog();
        var other = new StellarCloudCatalog();
        var nbt = new CompoundTag();
        nbt.putString("id", "ae2:processing_pattern");
        var a = first.upload(UUID.randomUUID(), nbt, new CompoundTag(), Set.of()).entry();
        var b = other.upload(UUID.randomUUID(), nbt, new CompoundTag(), Set.of()).entry();
        var owner = UUID.randomUUID();
        var second = UUID.randomUUID();
        assertTrue(first.claim(owner, a));
        assertTrue(other.claim(second, b));
        assertEquals(first.revision(), other.revision());
        assertEquals(first.leaseRevision(), other.leaseRevision());
        assertFalse(other.owns(owner, a));
        long content = first.revision(), leases = first.leaseRevision();
        first.release(owner, a);
        assertTrue(first.claim(second, a));
        assertFalse(first.owns(owner, a));
        assertEquals(content, first.revision());
        assertNotEquals(leases, first.leaseRevision());
        leases = first.leaseRevision();
        assertTrue(first.requestWithdrawal(a));
        assertNotEquals(content, first.revision());
        assertEquals(leases, first.leaseRevision());
    }

    @Test void checkBindingBeforeReusingOwnershipAndAlwaysServiceRetirements() throws IOException {
        var machine = Files.readString(ROOT.resolve("RecipeTypePatternBufferPartMachine.java"));
        var body = machine.substring(machine.indexOf("private void tickCloudPatternsChecked()"),
                machine.indexOf("private void clearCloudScan()"));
        int bind = body.indexOf("cloudSource.openPoll(cloudExecutorId)");
        int check = body.indexOf("checkedCloudSource != cloudSource");
        int drain = body.indexOf("if (cloudRetirementsPending) drainRetiredCloudSlots(null)");
        assertTrue(bind >= 0 && bind < check && check < drain);
        assertTrue(body.contains("sourceChanged || checkedCloudSource != cloudSource"));
        assertTrue(body.contains("revision < 0 || poll.revision() != revision"));
        assertTrue(body.contains("leases < 0 || leases != checkedCloudLeases || finishing"));
        assertTrue(body.contains("!poll.owns(slot.entry) || finished && !cloudDesiredKeys.contains(slot.key)"));
        assertTrue(body.contains("drainRetiredCloudSlots(replacementSource)"));
        assertTrue(body.contains("tick - cloudScanFinishedTick >= 100"));
        assertTrue(body.contains("else if (slot.retiring) cloudRetirementsPending = true"));
        assertEquals(1, machine.split("slot\\.retiring = true;", -1).length - 1);
        assertTrue(Files.readString(ROOT.resolve("cloud/StellarCloudSource.java"))
                .contains("default long leaseRevision() { return -1L; }"));
        assertTrue(Files.readString(ROOT.resolve("cloud/StellarCloudLibraryMachine.java"))
                .contains("leaseRevision() { return catalog.leaseRevision(); }"));
    }

    @Test void synchronousAnnouncementDoesNotClearSomeoneElsesPendingRefresh() throws IOException {
        var machine = Files.readString(ROOT.resolve("RecipeTypePatternBufferPartMachine.java"));
        var body = machine.substring(machine.indexOf("private void updateCloudPublication()"),
                machine.indexOf("private void setCloudPublished("));
        assertTrue(body.contains("if (!published.equals(cloudPublishedPatterns))"));
        assertFalse(body.substring(0, body.indexOf("private void notifyCloudPatterns()")).contains("needPatternSync"));
        assertTrue(body.contains("if (notifyingCloudPatterns)"));
        assertTrue(body.contains("ICraftingProvider.requestUpdate(node)"));
        assertTrue(body.contains("previous == node.getNode() && node.isActive()"));
        assertTrue(body.contains("grid == node.getGrid() && !cloudPublicationDirty"));
        assertTrue(body.contains("if (!delivered) needPatternSync = true;"));
        assertFalse(body.contains("needPatternSync = false"));
    }
}
