package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInstallation;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterLifecycle;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMaterialLayout;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMaterialState;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

final class StarLifterMaterialRender {
    private static final int WIDTH = 128;
    private static final String[] PRODUCTS = {"beam", "armor", "ceramic", "socket", "conduit", "magnet", "extractor",
            "stellar", "terminal", "interface", "manifold", "inner_latch", "controller",
            "controller_side", "controller_top", "controller_bottom", "interface_top", "interface_bottom",
            "conduit_cap", "ring/beam", "ring/armor", "ring/conduit", "beam_cap", "inner_latch_cap",
            "terminal_cap"};
    private static final Map<StarLifterInstallation, Atlas> ATLASES = new IdentityHashMap<>();
    private static final StarLifterPreviewSamples WORLD_SAMPLER = new StarLifterPreviewSamples();
    private static DynamicTexture sprites;

    private StarLifterMaterialRender() {}

    static String product(int role) { return PRODUCTS[role]; }

    record Reconstruction(float from, float tier, float age) {
        float fieldGain() {
            float down = smooth(age / 13);
            float up = smooth((age - 58) / 48);
            return 1 - .88f * down * (1 - up);
        }

        private static float smooth(float t) {
            t = Math.clamp(t, 0, 1);
            return t * t * (3 - 2 * t);
        }
    }

    static Reconstruction reconstruction(StarLifterInstallation installation, StarLifterVisualState visual, double tick) {
        var state = installation == null ? null : installation.materials();
        if (state == null) return new Reconstruction(visual.engineeringTier(), visual.engineeringTier(), StarLifterMaterialState.DURATION);
        boolean animate = ShanhaiUiClientConfig.starLifterMaterialUpgrade();
        float age = animate ? state.networkAge(tick) : StarLifterMaterialState.DURATION;
        return new Reconstruction(state.previousNetwork(), state.networkTier(), age);
    }

    static int spriteTexture() {
        if (sprites == null) sprites = loadSprites();
        return sprites.getId();
    }

    static void apply(ShaderInstance shader, StarLifterInstallation installation, int previewTier,
                      StarLifterVisualState visual, double tick, Animation animation) {
        shader.setSampler("MaterialSprites", spriteTexture());
        var state = installation == null ? null : installation.materials();
        if (state != null) {
            var atlas = ATLASES.computeIfAbsent(installation, ignored -> new Atlas(state.size()));
            atlas.update(state);
            shader.setSampler("MaterialCells", atlas.texture);
        }
        boolean upgrade = ShanhaiUiClientConfig.starLifterMaterialUpgrade() && animation.quality() >= 3;
        var reconstruction = reconstruction(installation, visual, tick);
        shader.safeGetUniform("MaterialTier").set(state == null ? previewTier : -1f);
        shader.safeGetUniform("LegacySurface").set(animation == Animation.STATIC ? 1 : 0);
        shader.safeGetUniform("MetricScale").set((installation == null ? StarLifterGeometry.DEFAULT_RADIUS : installation.radius()) / 2);
        float age = upgrade ? reconstruction.age() : StarLifterMaterialState.DURATION;
        shader.safeGetUniform("MaterialTimeline").set(reconstruction.from(), reconstruction.tier(), age,
                state == null || !upgrade ? 127 : (float) Math.clamp(tick - state.tick(), 0, 127));
        animation.bind(shader);
    }

    record Animation(float drive, float seconds, float charge, float load, float glow, float fault, float quality,
                     boolean phase, float scan, float recovery, float idle, float nodeFaults) {
        static final Animation STATIC = new Animation(0, 0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0);

        void bind(ShaderInstance shader) {
            shader.safeGetUniform("MaterialMotion").set(drive, seconds, charge, load);
            shader.safeGetUniform("MaterialOptions").set(glow, fault, quality, phase ? 1 : 0);
            shader.safeGetUniform("MaterialSignal").set(scan, recovery, idle, nodeFaults);
        }
    }

    static Animation animation(StarLifterInstallation installation, StarLifterVisualState visual,
                               double tick, double ringTicks, int detail) {
        var telemetry = visual.ring();
        var stage = visual.stage(tick);
        float charge = switch (stage) {
            case PRECHARGE, SPIN_UP, FIELD_ESTABLISHMENT, STELLAR_CAPTURE, ACTIVE, HIGH_LOAD, LIMIT_LOAD -> visual.charge(tick);
            default -> 0;
        };
        float load = telemetry.loadAt(tick);
        float fault = visual.protection(tick);
        float scan = switch (stage) {
            case SELF_CHECK, SCANNING -> Math.max(.35f, telemetry.scanAt(visual.mode(), tick));
            case PRECHARGE, SPIN_UP, FIELD_ESTABLISHMENT, STELLAR_CAPTURE -> 4 * charge * (1 - charge);
            default -> 0;
        };
        float idle = stage == StarLifterLifecycle.Stage.STANDBY ? .14f : 0;
        float shutdown = stage == StarLifterLifecycle.Stage.SHUTDOWN ? visual.charge(tick) : 0;
        float speed = ShanhaiUiClientConfig.starLifterMaterialSpeed();
        long origin = installation == null ? 0 : installation.startTick();
        int seed = installation == null ? 0 : Math.floorMod(installation.name().hashCode(), 144);
        float seconds = (float) (((tick - origin) * speed / 20 + seed) % 288);
        float drive = (float) ((ringTicks * speed / 60) % 96);
        int quality = Math.min(detail, ShanhaiUiClientConfig.starLifterMaterialQuality());
        return new Animation(drive, seconds, charge, load, ShanhaiUiClientConfig.starLifterMaterialGlow(), fault, quality,
                ShanhaiUiClientConfig.starLifterMaterialDistortion(), scan, shutdown, idle, telemetry.nodes());
    }

    static int bindWorldAtlas(int atlas) { return WORLD_SAMPLER.bindAtlas(atlas); }

    static void drawFixtures(VertexBuffer buffer, ShaderInstance shader, Matrix4f pose, Matrix4f projection) {
        shader.setSampler("Sampler0", RenderSystem.getShaderTexture(0));
        shader.MODEL_VIEW_MATRIX.set(pose);
        shader.PROJECTION_MATRIX.set(projection);
        shader.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        shader.FOG_START.set(RenderSystem.getShaderFogStart());
        shader.FOG_END.set(RenderSystem.getShaderFogEnd());
        shader.FOG_COLOR.set(RenderSystem.getShaderFogColor());
        buffer.bind();
        shader.apply();
        // The opaque material program applies its blend state when bound.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        try {
            buffer.draw();
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            shader.clear();
        }
    }

    static void surface(ShaderInstance shader, int ring) {
        shader.safeGetUniform("MaterialRing").set(ring);
        if (ring >= 0) {
            var geometry = StarLifterGeometry.RINGS.get(ring);
            shader.safeGetUniform("MaterialRingOrigin").set(StarLifterMaterialLayout.ringOrigin(ring));
            shader.safeGetUniform("RingSection").set((float) geometry.radius(), (float) geometry.width(), (float) geometry.height());
            if (ring == StarLifterGeometry.COLLECTOR) {
                shader.safeGetUniform("CollectorOffset").set((float) (StarLifterGeometry.collectorFaceAngle(0) / (2 * Math.PI)));
            }
        }
    }

    private static DynamicTexture loadSprites() {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var image = new NativeImage(PRODUCTS.length * 2, 8, true);
        for (int role = 0; role < PRODUCTS.length; role++) {
            for (int tier = 1; tier <= 4; tier++) {
                String face = PRODUCTS[role] + (tier == 1 ? "" : "_" + tier);
                var base = new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/star_lifter/" + face);
                writeUv(image, role, tier - 1, atlas.apply(base));
                if (hasMask(role, tier)) {
                    var mask = new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/star_lifter/emission/" + face);
                    var sprite = atlas.apply(mask);
                    if (sprite.contents().name().equals(mask)) writeUv(image, role, tier + 3, sprite);
                }
            }
        }
        return new DynamicTexture(image);
    }

    static boolean hasMask(int role, int tier) {
        return (role >= 3 && role <= 12 && (role != 7 || tier == 1))
                || role == 18 || (role == 21 && tier > 1);
    }

    private static void writeUv(NativeImage image, int role, int row, TextureAtlasSprite sprite) {
        image.setPixelRGBA(2 * role, row, packUv(sprite.getU0(), sprite.getV0()));
        image.setPixelRGBA(2 * role + 1, row, packUv(sprite.getU1(), sprite.getV1()));
    }

    private static int packUv(float u, float v) {
        return Math.round(u * 65535) | Math.round(v * 65535) << 16;
    }

    static int detail(double distance) {
        int limit = switch (ShanhaiUiClientConfig.StarLifterFxQuality.current()) {
            case LOW -> 1;
            case MEDIUM -> 2;
            default -> 4;
        };
        return Math.min(limit, distance > 220 ? 1 : distance > 110 ? 2 : 4);
    }

    static void synchronize(List<StarLifterInstallation> previous, List<StarLifterInstallation> current) {
        for (var old : previous) {
            var atlas = ATLASES.remove(old);
            if (atlas == null) continue;
            var same = current.stream().filter(site -> site.name().equals(old.name()) && site.startTick() == old.startTick()
                    && site.materials() != null && site.materials().size() == atlas.state.size()).findFirst();
            if (same.isPresent()) {
                ATLASES.put(same.get(), atlas);
            } else {
                atlas.texture.close();
            }
        }
    }

    static void release() {
        ATLASES.values().forEach(atlas -> atlas.texture.close());
        ATLASES.clear();
        WORLD_SAMPLER.close();
        if (sprites != null) sprites.close();
        sprites = null;
    }

    private static final class Atlas {
        private final DynamicTexture texture;
        private StarLifterMaterialState state;

        private Atlas(int size) {
            texture = new DynamicTexture(new NativeImage(WIDTH, (size + WIDTH - 1) / WIDTH, false));
        }

        private void update(StarLifterMaterialState next) {
            if (state == next) return;
            var pixels = texture.getPixels();
            for (int i = 0; i < next.size(); i++) {
                pixels.setPixelRGBA(i % WIDTH, i / WIDTH, 0xff000000 | next.age(i) << 16
                        | Math.round(next.from(i) * 32) << 8 | next.target(i));
            }
            texture.upload();
            state = next;
        }
    }
}
