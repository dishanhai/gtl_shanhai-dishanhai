package com.dishanhai.uge.acceptance;

import com.mojang.brigadier.CommandDispatcher;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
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
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

@Mod(value = "uge_neoforge_acceptance", dist = Dist.CLIENT)
public final class GuideNeoForgeProbe {
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
    private final CommandSourceStack source = new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO,
        null, 0, "UGE QA", Component.empty(), null, null);
    private int stage;
    private int ticks;
    private int directoryScroll;
    private String archiveRoute;

    public GuideNeoForgeProbe() {
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (stage < 0 || client.getOverlay() != null || stage == 0 && !(client.screen instanceof TitleScreen)) return;
        if (++ticks < 16) return;
        ticks = 0;
        try {
            var screen = client.screen;
            switch (stage++) {
                case 0 -> {
                    var context = CommandBuildContext.simple(HolderLookup.Provider.create(Stream.empty()),
                        FeatureFlags.DEFAULT_FLAGS);
                    NeoForge.EVENT_BUS.post(new RegisterClientCommandsEvent(dispatcher, context));
                    command("ukn");
                }
                case 1 -> {
                    check(field(screen, "route").getClass().getSimpleName().equals("Home"), "bare command opens directory");
                    capture(client, "01-directory.png");
                    var directory = (List<?>) field(screen, "directory");
                    check(directory.size() > 10, "directory contains packaged guides");
                    screen.mouseScrolled(75, 120, 0, -2);
                    directoryScroll = (Integer) field(screen, "scroll");
                    check(directoryScroll > 0, "directory accepts scrolling");
                    ((Button) ((List<?>) field(screen, "directoryButtons")).getFirst()).onPress();
                    archiveRoute = field(screen, "route").toString();
                    check(archiveRoute.startsWith("Archive"), "directory opens archive by stable route");
                }
                case 2 -> {
                    capture(client, "02-open-archive.png");
                    check(screen.keyPressed(GLFW.GLFW_KEY_LEFT, 0, GLFW.GLFW_MOD_ALT), "Alt-Left traverses to directory");
                    check(field(screen, "route").getClass().getSimpleName().equals("Home"), "directory route restored");
                    check((Integer) field(screen, "scroll") == directoryScroll, "directory scroll restored");
                    check(screen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, GLFW.GLFW_MOD_ALT), "Alt-Right traverses to archive");
                    check(field(screen, "route").toString().equals(archiveRoute), "archive route restored");
                    ((Button) screen.children().get(3)).onPress();
                }
                case 3 -> {
                    check(screen.getClass().getSimpleName().equals("NeoGuideSearchScreen"), "UUK search opens from archive toolbar");
                    var input = (AbstractWidget) field(screen, "field");
                    for (char ch : "ITC-GX-001".toCharArray()) input.charTyped(ch, 0);
                }
                case 4 -> {
                    var hits = (List<?>) field(screen, "results");
                    if (hits.isEmpty()) {
                        if (ticks < 120 && ++searchWait <= 6) {
                            stage--;
                            return;
                        }
                    }
                    check(!hits.isEmpty(), "packaged engineering number is searchable");
                    capture(client, "03-global-search.png");
                    ((Button) ((List<?>) field(screen, "buttons")).getFirst()).onPress();
                }
                case 5 -> {
                    check(field(screen, "route").toString().contains("gt_shanhai:guixu"), "search links to exact public Guixu archive");
                    command("ukn gt_shanhai:star_lifter#magnetic-coupling");
                }
                case 6 -> {
                    check(field(screen, "route").toString().contains("gt_shanhai:star_lifter#magnetic-coupling"), "deep command retains anchor");
                    capture(client, "04-deep-anchor.png");
                    int anchorScroll = (Integer) field(screen, "scroll");
                    check(anchorScroll > 0, "deep archive opens at a scrolled anchor");
                    ((Button) screen.children().get(2)).onPress();
                    check(field(screen, "route").getClass().getSimpleName().equals("Home"), "home action opens directory from archive");
                    check(screen.keyPressed(GLFW.GLFW_KEY_LEFT, 0, GLFW.GLFW_MOD_ALT), "Alt-Left traverses to deep archive");
                    check((Integer) field(screen, "scroll") == anchorScroll, "deep archive scrolling restored");
                }
                case 7 -> {
                    System.out.println("[UKN-ROUTE-QA] COMPLETE");
                    stage = -1;
                    client.stop();
                }
                default -> throw new IllegalStateException("Unexpected probe stage");
            }
        } catch (Exception error) {
            stage = -1;
            System.err.println("[UKN-ROUTE-QA] FAIL " + error);
            error.printStackTrace();
            client.stop();
        }
    }

    private static void capture(Minecraft client, String name) {
        Screenshot.grab(client.gameDirectory, name, client.getMainRenderTarget(), message -> {
            System.out.println("[UKN-ROUTE-QA] SCREENSHOT " + name + " " + message.getString());
        });
    }
    private int searchWait;
    private void command(String value) throws Exception {
        check(dispatcher.execute(value, source) == 1, "command " + value);
    }

    private static Object field(Object object, String name) throws Exception {
        var field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new IllegalStateException(label);
        System.out.println("[UKN-ROUTE-QA] PASS " + label);
    }
}