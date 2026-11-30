package com.dishanhai.gt_shanhai.client.guide;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive;
import com.dishanhai.gt_shanhai.common.machine.starlifter.NexusArtwork;
import com.dishanhai.uge.GuideId;
import com.dishanhai.uge.GuideDestination;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge lifecycle and player-facing entry to the local knowledge terminal. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class GuideForge {
    private GuideForge() {}

    @SubscribeEvent
    public static void registerCommand(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ukn")
                .executes(context -> {
                    Minecraft.getInstance().tell(StellarEngineeringArchive::openWorkspace);
                    return 1;
                })
                .then(Commands.literal("profile")
                        .then(Commands.literal("start").executes(context -> {
                            ArchivePerformance.start();
                            context.getSource().sendSuccess(() -> Component.translatable("gt_shanhai.ukn.profile.started"), false);
                            return 1;
                        }))
                        .then(Commands.literal("report").executes(context -> report(context.getSource())))
                        .then(Commands.literal("stop").executes(context -> {
                            ArchivePerformance.stop();
                            return report(context.getSource());
                        })))
                .then(Commands.argument("document", StringArgumentType.greedyString())
                        .suggests((context, builder) -> {
                            String input = builder.getRemaining();
                            var documents = GuideResources.INSTANCE.getLibrary().getDocuments();
                            int separator = input.indexOf('#');
                            if (separator < 0) {
                                documents.values().stream().filter(doc -> doc.getPubliclyReadable())
                                        .map(doc -> doc.getId().toString()).filter(id -> id.startsWith(input))
                                        .sorted().forEach(builder::suggest);
                            } else {
                                String id = input.substring(0, separator);
                                for (var document : documents.values()) {
                                    if (!document.getPubliclyReadable() || !document.getId().toString().equals(id)) continue;
                                    document.getHeadings().stream().map(heading -> id + "#" + heading.getAnchor())
                                            .filter(path -> path.startsWith(input)).forEach(builder::suggest);
                                    document.getComponentAnchors().stream().map(anchor -> id + "#" + anchor)
                                            .filter(path -> path.startsWith(input)).forEach(builder::suggest);
                                }
                            }
                            return builder.buildFuture();
                        })
                        .executes(context -> open(context.getSource(), StringArgumentType.getString(context, "document")))));
        event.getDispatcher().register(Commands.literal("ugs")
                .then(Commands.literal("inspect")
                        .executes(context -> {
                            KnowledgeInspectorScreen.open("");
                            return 1;
                        })
                        .then(Commands.argument("resource", StringArgumentType.greedyString()).executes(context -> {
                            KnowledgeInspectorScreen.open(StringArgumentType.getString(context, "resource"));
                            return 1;
                        }))));
    }

    private static int report(CommandSourceStack source) {
        for (var line : ArchivePerformance.report()) source.sendSuccess(() -> Component.literal(line), false);
        return 1;
    }

    private static int open(CommandSourceStack source, String target) {
        int separator = target.indexOf('#');
        String id = separator < 0 ? target : target.substring(0, separator);
        String anchor = separator < 0 ? null : target.substring(separator + 1);
        try {
            var guideId = GuideId.parse(id);
            if (GuideResources.INSTANCE.getLibrary().canOpen(new GuideDestination(guideId, anchor))) {
                Minecraft.getInstance().tell(() -> StellarEngineeringArchive.openPublic(guideId, anchor));
                return 1;
            }
        } catch (IllegalArgumentException invalidId) {
            source.sendFailure(Component.translatable("gt_shanhai.ukn.invalid_id", id));
            return 0;
        }
        source.sendFailure(Component.translatable("gt_shanhai.ukn.missing", target));
        return 0;
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Resources {
        private Resources() {}

        @SubscribeEvent
        public static void register(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener(GuideResources.INSTANCE);
            event.registerReloadListener(NexusArtwork.INSTANCE);
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) {
            KnowledgeAccess.register(event);
        }

        @SubscribeEvent
        public static void setup(FMLClientSetupEvent event) {
            MinecraftForge.EVENT_BUS.register(KnowledgeAccess.class);
            MinecraftForge.EVENT_BUS.register(KnowledgeHints.class);
            event.enqueueWork(RecipeViewerKnowledgeContext::register);
        }
    }
}
