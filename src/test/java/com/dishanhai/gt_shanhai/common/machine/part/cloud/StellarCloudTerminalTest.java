package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Inspect the Forge entry points without initializing the live AE grid or registering a network channel in JUnit. */
class StellarCloudTerminalTest {
    private static final String ROOT = "com/dishanhai/gt_shanhai/";
    private static final String CLOUD = ROOT + "common/machine/part/cloud/";
    private static final String MACHINE = CLOUD + "StellarCloudLibraryMachine";
    private static final String TERMINAL = CLOUD + "StellarCloudTerminal";

    @Test void remoteEntryUsesTheSameDiscoveryAsEncodingAndSendsNoTargetIdentity() throws IOException {
        var open = calls(TERMINAL, "open");
        assertTrue(open.containsAll(List.of("getPlayer", "stillValid", "isSpectator", "getTarget", "getActionableNode",
                "terminalLibrary", "isInvalid", "openUI")));
        assertTrue(open.indexOf("isInvalid") < open.indexOf("openUI"));
        assertTrue(calls(MACHINE, "uploadFromTerminal").contains("terminalLibrary"));
        assertTrue(calls(MACHINE, "terminalLibrary").containsAll(List.of("isActive", "getMachineNodes",
                "connectedController", "authorized")));
        assertTrue(calls(TERMINAL, "writeHolderToSyncData").isEmpty());
    }

    @Test void readAndWriteKeepBothEntryPathsAndRecheckTheNetworkAndMembership() throws IOException {
        assertTrue(calls(MACHINE + "$Session", "canRead").containsAll(List.of("openingAuthorized", "permits")));
        assertTrue(calls(MACHINE + "$Session", "actionAuthorized").containsAll(List.of("getModularUI", "canRead")));
        assertTrue(calls(MACHINE, "openingAuthorized").containsAll(List.of("distanceToSqr", "mayInteract", "authorized")));
        assertTrue(calls(MACHINE, "permitsTerminal").containsAll(List.of("mayInteract", "authorized", "connectedController")));
        assertTrue(calls(TERMINAL + "$Holder", "permits").contains("isInvalid"));
        assertTrue(calls(TERMINAL + "$Connection", "valid").containsAll(List.of("isSpectator", "isAlive",
                "currentNode", "isActive", "getGrid", "permitsTerminal")));
    }

    @Test void wiredTerminalsCheckTheActualPartAndWirelessTerminalsUseTheAePowerLifecycle() throws IOException {
        var node = calls(TERMINAL + "$Connection", "currentNode");
        assertTrue(node.containsAll(List.of("getPart", "isInWorld", "getSide", "reachable", "present",
                "getTickCount", "onBroadcastChanges")));
        assertFalse(node.contains("drainPower"), "AE2 already drains the terminal during onBroadcastChanges");
        assertTrue(calls(TERMINAL + "$Connection", "reachable").containsAll(List.of("distanceToSqr",
                "hasChunkAt", "getBlockEntity", "mayInteract")));
    }

    private static List<String> calls(String owner, String method) throws IOException {
        var node = new ClassNode();
        try (var in = StellarCloudTerminalTest.class.getResourceAsStream("/" + owner + ".class")) {
            assertNotNull(in, owner);
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        var body = node.methods.stream().filter(m -> m.name.equals(method) && (m.access & 0x0040) == 0)
                .findFirst().orElseThrow();
        List<String> names = new ArrayList<>();
        for (var instruction : body.instructions) {
            if (instruction instanceof MethodInsnNode call) names.add(call.name);
        }
        return names;
    }
}
