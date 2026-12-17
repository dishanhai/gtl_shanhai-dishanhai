package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.gregtechceu.gtceu.api.capability.IOpticalComputationHatch;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNode;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumComputation.Route.CLOUD;
import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumComputation.Route.WIRE;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumComputationTest {
    @Test
    void cloudOnlyOffersDirectTeamProvidersAndStopsAtFirstPayment() {
        var unrelated = new Node(false);
        var source = new Node(false);
        var cloud = new Node(false, unrelated, source, source);
        int[] offered = {0};
        assertTrue(CLOUD.draw(cloud, provider -> {
            offered[0]++;
            return provider == source;
        }, false));
        assertEquals(2, offered[0]);
        assertEquals(0, cloud.transferred);
        assertFalse(CLOUD.draw(new Node(false, new Node(true, source)), source::equals, false));
        cloud.online = false;
        assertFalse(CLOUD.draw(cloud, source::equals, false));
    }

    @Test
    void opticalConnectionRequiresLiveTransmitterAndOnlyLightsForAPaidStep() {
        var source = new Node(false);
        var transmitter = new Node(true, source);
        var wire = new Node(false, transmitter);
        assertFalse(WIRE.draw(new Node(false, source), source::equals, false));
        assertFalse(WIRE.draw(new Node(false, new Node(false, source)), source::equals, false));
        transmitter.bridge = true;
        assertFalse(WIRE.draw(wire, source::equals, false));
        transmitter.bridge = false;
        assertTrue(WIRE.draw(wire, source::equals, true));
        assertFalse(WIRE.draw(wire, provider -> false, false));
        assertEquals(0, wire.transferred);
        assertTrue(WIRE.draw(wire, source::equals, false));
        assertEquals(64, wire.transferred);
        transmitter.online = false;
        assertFalse(WIRE.draw(wire, source::equals, false));
        transmitter.online = true;
        wire.online = false;
        assertFalse(WIRE.draw(wire, source::equals, false));
        assertEquals(64, wire.transferred);
    }

    private static final class Node implements ComputationNode, IOpticalComputationHatch {
        final boolean transmitter;
        final List<IOpticalComputationProvider> links;
        boolean online = true;
        boolean bridge;
        long transferred;

        Node(boolean transmitter, IOpticalComputationProvider... links) {
            this.transmitter = transmitter;
            this.links = List.of(links);
        }

        @Override public boolean isTransmitter() { return transmitter; }
        @Override public boolean gtlcore$computationOnline() { return online; }
        @Override public boolean gtlcore$requiresComputationBridge() { return bridge; }
        @Override public List<IOpticalComputationProvider> gtlcore$computationLinks() { return links; }
        @Override public void gtlcore$computationTransferred(long amount) { transferred += amount; }
        @Override public int requestCWUt(int amount, boolean simulate, Collection<IOpticalComputationProvider> seen) {
            throw new AssertionError("Do not charge the entire pool");
        }
        @Override public int getMaxCWUt(Collection<IOpticalComputationProvider> seen) { return 0; }
        @Override public boolean canBridge(Collection<IOpticalComputationProvider> seen) { return false; }
    }
}
