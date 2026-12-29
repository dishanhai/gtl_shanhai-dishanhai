package com.dishanhai.gt_shanhai.mixin;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Check the actual AE2 and ExtendedAE hooks without booting a Minecraft client. */
class PatternAccessCloudMixinTest {
    private static final String ROOT = "com/dishanhai/gt_shanhai/";
    private static final String EXTENDED = "com/glodblock/github/extendedae/";
    private static final String SCREEN = "appeng/client/gui/AEBaseScreen";
    private static final String MENU = "appeng/menu/implementations/PatternAccessTermMenu";
    private static final String MIXIN = "PatternAccessCloudScreenMixin";

    @Test
    void oneClientHookCoversWiredAndWirelessTerminals() throws IOException {
        var config = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/gt_shanhai.ae2.mixin.json"))).getAsJsonObject();
        assertEquals(1, config.getAsJsonArray("client").asList().stream()
                .filter(entry -> entry.getAsString().equals(MIXIN)).count());
        assertTrue(config.getAsJsonArray("mixins").asList().stream()
                .noneMatch(entry -> entry.getAsString().equals(MIXIN)));
        assertEquals(SCREEN, read("appeng/client/gui/me/patternaccess/PatternAccessTermScreen").superName);
        var extended = read(EXTENDED + "client/gui/GuiExPatternTerminal");
        var menu = read(EXTENDED + "container/ContainerExPatternTerminal");
        assertEquals(SCREEN, extended.superName);
        assertEquals(MENU, menu.superName);
        assertEquals(extended.name, read(ROOT + "client/gui/terminal/ShanhaiPatternManagementScreen").superName);
        assertEquals(menu.name, read(ROOT + "common/item/terminal/ShanhaiPatternManagementMenu").superName);
    }

    @Test
    void hookMatchesConstructorAndChecksMenuAndPeerBeforeAddingButton() throws IOException {
        var ctor = read(SCREEN).methods.stream().filter(m -> m.name.equals("<init>")).findFirst().orElseThrow();
        var hook = read(ROOT + "mixin/" + MIXIN).methods.stream()
                .filter(m -> m.name.endsWith("$addCloudLibrary")).findFirst().orElseThrow();
        var inject = hook.visibleAnnotations.stream().filter(a -> a.desc.endsWith("/Inject;")).findFirst().orElseThrow();
        assertEquals(List.of(ctor.name + ctor.desc), inject.values.get(inject.values.indexOf("method") + 1));
        boolean menuChecked = false, peerChecked = false;
        int buttons = 0;
        for (var instruction : hook.instructions) {
            if (instruction instanceof TypeInsnNode type && type.getOpcode() == Opcodes.INSTANCEOF
                    && type.desc.equals(MENU)) menuChecked = true;
            if (!(instruction instanceof MethodInsnNode call)) continue;
            if (call.owner.equals(ROOT + "network/StellarCloudTerminalNetwork") && call.name.equals("supported")) {
                assertTrue(menuChecked);
                peerChecked = true;
            }
            if (call.name.equals("addToLeftToolbar")) {
                assertTrue(peerChecked);
                buttons++;
            }
        }
        assertEquals(1, buttons);
    }

    private static ClassNode read(String name) throws IOException {
        try (var input = PatternAccessCloudMixinTest.class.getResourceAsStream("/" + name + ".class")) {
            assertNotNull(input, name);
            var result = new ClassNode();
            new ClassReader(input).accept(result, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return result;
        }
    }
}
