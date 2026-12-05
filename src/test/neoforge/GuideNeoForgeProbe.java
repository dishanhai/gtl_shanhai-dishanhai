package com.dishanhai.uge.acceptance;

import com.mojang.brigadier.CommandDispatcher;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Test-only client mod. Posts the normal client command registration event against the menu. */
@Mod(value = "uge_neoforge_acceptance", dist = Dist.CLIENT)
public final class GuideNeoForgeProbe {
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
    private final CommandSourceStack source = new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO,
            null, 0, "UGE QA", Component.empty(), null, null);
    private int stage;
    private int delay;

    public GuideNeoForgeProbe() {
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (stage < 0 || stage == 0 && !(client.screen instanceof TitleScreen)) return;
        if (delay++ < 20) return;
        delay = 0;
        try {
            switch (stage++) {
                case 0 -> {
                    var context = CommandBuildContext.simple(HolderLookup.Provider.create(Stream.empty()),
                            FeatureFlags.DEFAULT_FLAGS);
                    NeoForge.EVENT_BUS.post(new RegisterClientCommandsEvent(dispatcher, context));
                    execute("ukn");
                }
                case 1 -> {
                    verify(client, "NeoGuideScreen");
                    checkDirectoryFocus(client);
                    execute("ukn gt_shanhai:star_lifter#magnetic-coupling");
                }
                case 2 -> {
                    verify(client, "NeoGuideScreen");
                    execute("ukn gt_shanhai:star_lifter_components#components");
                }
                case 3 -> {
                    verify(client, "NeoGuideScreen");
                    execute("ugs inspect gt_shanhai:star_lifter");
                }
                case 4 -> {
                    verify(client, "NeoInspectionScreen");
                    if (ModList.get().isLoaded("kubejs")) {
                        execute("ukn kubejs:uge_generated#patch");
                    } else {
                        System.out.println("[UGE-NEOFORGE-QA] COMPLETE without KubeJS");
                        stage = -1;
                        client.stop();
                    }
                }
                case 5 -> {
                    verify(client, "NeoGuideScreen");
                    execute("ukn kubejs:uge_generated_markdown#fixture");
                }
                case 6 -> {
                    verify(client, "NeoGuideScreen");
                    System.out.println("[UGE-NEOFORGE-QA] COMPLETE with KubeJS");
                    stage = -1;
                    client.stop();
                }
                default -> throw new IllegalStateException("Unexpected probe stage");
            }
        } catch (Exception error) {
            stage = -1;
            System.err.println("[UGE-NEOFORGE-QA] FAIL " + error);
            error.printStackTrace();
            client.stop();
        }
    }

    private void execute(String command) throws Exception {
        if (dispatcher.execute(command, source) != 1) throw new IllegalStateException("Command failed: " + command);
        System.out.println("[UGE-NEOFORGE-QA] PASS " + command);
    }

    private static void checkDirectoryFocus(Minecraft client) throws ReflectiveOperationException {
        var screen = client.screen;
        var field = screen.getClass().getDeclaredField("directoryButtons");
        field.setAccessible(true);
        var rows = (List<?>) field.get(screen);
        if (rows.size() < 4) throw new IllegalStateException("Directory focus probe needs at least four visible rows");
        var document = (Button) rows.get(3);
        var title = document.getMessage();
        screen.setFocused(document);
        screen.mouseScrolled(75, 120, 0, -1);
        if (rows.getFirst() != screen.getFocused() || !((Button) rows.getFirst()).getMessage().equals(title)) {
            throw new IllegalStateException("Directory focus changed to another document");
        }
        screen.mouseScrolled(75, 120, 0, -1);
        if (screen.children().getFirst() != screen.getFocused()) {
            throw new IllegalStateException("Focus should return to Back when its document scrolls out of view");
        }
        System.out.println("[UGE-NEOFORGE-QA] PASS directory focus survives scrolling and returns to Back when clipped");
    }

    private static void verify(Minecraft client, String name) {
        if (client.screen == null || !client.screen.getClass().getName().endsWith(name)) {
            throw new IllegalStateException("Expected " + name);
        }
    }
}
