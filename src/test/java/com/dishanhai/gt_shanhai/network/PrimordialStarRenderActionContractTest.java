package com.dishanhai.gt_shanhai.network;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PrimordialStarRenderActionContractTest {

    @Test
    void serverDispatchIsGatedByTheLiveLocalEngineAndItsCurrentMenu() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/dishanhai/gt_shanhai/network/PrimordialStarRenderActionPacket.java"));
        int dispatch = source.indexOf("switch (packet.action)");
        assertTrue(dispatch >= 0);
        String guards = source.substring(0, dispatch);
        for (String guard : new String[]{
                "player == null || player.isSpectator()", "!level.isLoaded(packet.pos)",
                "!player.canReach(packet.pos, 0)", "!level.mayInteract(player, packet.pos)",
                "MetaMachine.getMachine(level, packet.pos)", "machine instanceof GuixuVisionCoreMachine",
                "machine.isInvalid()", "player.containerMenu instanceof ModularUIContainer menu",
                "menu.getModularUI().holder != machine"}) {
            assertTrue(guards.contains(guard), guard);
        }
    }
}
