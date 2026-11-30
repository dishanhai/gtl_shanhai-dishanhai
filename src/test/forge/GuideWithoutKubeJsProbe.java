package com.dishanhai.uge.acceptance;

import java.lang.reflect.InvocationTargetException;
import java.util.Map;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/** Included only in an isolated Forge acceptance instance. Runs after the title screen loads. */
@Mod("uge_forge_acceptance")
public final class GuideWithoutKubeJsProbe {
    private int step;
    private int delay;

    public GuideWithoutKubeJsProbe() {
        MinecraftForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || step < 0) return;
        try {
            Class<?> mc = Class.forName("net.minecraft.client.Minecraft");
            Object client = mc.getMethod("m_91087_").invoke(null);
            Object screen = mc.getField("f_91080_").get(client);
            if (step == 0 && (screen == null || mc.getMethod("m_91265_").invoke(client) != null)) {
                delay = 0;
                return;
            }
            if (delay++ < 30) return;
            delay = 0;
            switch (step++) {
                case 0 -> {
                    if (ModList.get().isLoaded("kubejs")) throw new IllegalStateException("KubeJS is loaded");
                    verifyLibraryAndOpen("gt_shanhai:star_lifter", "magnetic-coupling");
                }
                case 1 -> {
                    verifyScreen(screen, "StellarEngineeringArchive");
                    close(screen);
                    verifyLibraryAndOpen("gt_shanhai:star_lifter_components", "components");
                }
                case 2 -> {
                    verifyScreen(screen, "StellarEngineeringArchive");
                    if (Boolean.getBoolean("uge.qa.resourcePack")) verifyResourcePack();
                    System.out.println("[UGE-NO-KUBEJS] COMPLETE Forge title screen and both guide readers");
                    step = -1;
                    mc.getMethod("m_91395_").invoke(client);
                }
                default -> throw new IllegalStateException("Unexpected probe step");
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            step = -1;
            Throwable cause = error instanceof InvocationTargetException invocation ? invocation.getCause() : error;
            System.err.println("[UGE-NO-KUBEJS] FAIL " + cause);
            cause.printStackTrace();
        }
    }

    private static void verifyLibraryAndOpen(String id, String anchor) throws ReflectiveOperationException {
        var loader = Class.forName("com.dishanhai.gt_shanhai.client.guide.GuideResources");
        Object resource = loader.getField("INSTANCE").get(null);
        Object library = loader.getMethod("getLibrary").invoke(resource);
        Class<?> guideId = Class.forName("com.dishanhai.uge.GuideId");
        Object target = guideId.getMethod("parse", String.class).invoke(null, id);
        var docs = (Map<?, ?>) library.getClass().getMethod("getDocuments").invoke(library);
        if (!docs.containsKey(target)) throw new IllegalStateException("Missing guide " + id);
        var archive = Class.forName("com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive");
        if (!Boolean.TRUE.equals(archive.getMethod("openPublic", guideId, String.class).invoke(null, target, anchor))) {
            throw new IllegalStateException("Could not open guide " + id);
        }
        System.out.println("[UGE-NO-KUBEJS] PASS " + id + "#" + anchor);
    }

    private static void verifyScreen(Object screen, String name) {
        if (screen == null || !screen.getClass().getName().endsWith(name)) {
            throw new IllegalStateException("Expected " + name + ", got " + screen);
        }
    }

    private static void verifyResourcePack() throws ReflectiveOperationException {
        var loader = Class.forName("com.dishanhai.gt_shanhai.client.guide.GuideResources");
        Object resources = loader.getField("INSTANCE").get(null);
        Object build = loader.getMethod("getLatestBuild").invoke(resources);
        Object library = loader.getMethod("getLibrary").invoke(resources);
        Class<?> id = Class.forName("com.dishanhai.uge.GuideId");
        Object target = id.getMethod("parse", String.class).invoke(null, "gt_shanhai:star_lifter_components");
        var docs = (Map<?, ?>) library.getClass().getMethod("getDocuments").invoke(library);
        Object doc = docs.get(target);
        Object origin = doc.getClass().getMethod("getOrigin").invoke(doc);
        Object resourceId = origin.getClass().getMethod("getResource").invoke(origin);
        var metadata = (Map<?, ?>) doc.getClass().getMethod("getMetadata").invoke(doc);
        var overrides = (Map<?, ?>) build.getClass().getMethod("getOverrides").invoke(build);
        var providers = (java.util.List<?>) overrides.get(resourceId);
        if (!"UGE resource pack precedence fixture".equals(metadata.get("subtitle"))
                || providers.size() < 2 || !providers.getLast().toString().contains("ukd_acceptance_override")) {
            throw new IllegalStateException("Resource pack override not selected: " + providers);
        }
        System.out.println("[UGE-NO-KUBEJS] PASS actual resource pack priority and override stack");
    }

    private static void close(Object screen) throws ReflectiveOperationException {
        screen.getClass().getMethod("m_7379_").invoke(screen);
    }
}
