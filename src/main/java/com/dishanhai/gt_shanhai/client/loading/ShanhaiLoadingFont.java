package com.dishanhai.gt_shanhai.client.loading;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.Util;
import java.util.concurrent.CompletableFuture;
import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;

/** 山海：啟動時不依賴尚在 reload 的 FontManager、資源包或中文語言檔。 */
final class ShanhaiLoadingFont {
    private static final String ROOT = "/assets/gt_shanhai/textures/gui/loading/shanhai_loading_font";
    private static ShanhaiLoadingFont instance;
    private static CompletableFuture<Atlas> prepared;
    final ResourceLocation texture;
    private final String characters;
    private final float[] advances;
    private final LinkedHashMap<String, Float> measured = new LinkedHashMap<>(64, .75f, true);
    private final int cell, columns, width, height, fontSize;

    private ShanhaiLoadingFont(Atlas atlas) {
        characters = atlas.characters;
        cell = atlas.cell;
        columns = atlas.columns;
        width = atlas.width;
        height = atlas.height;
        fontSize = atlas.fontSize;
        advances = atlas.advances;
        DynamicTexture glyphs = new DynamicTexture(atlas.pixels);
        glyphs.setFilter(true, false);
        texture = Minecraft.getInstance().getTextureManager().register("shanhai_loading_font", glyphs);
    }

    private static Atlas prepare() {
        try (InputStream metadata = resource(".json");
                var reader = new InputStreamReader(metadata, StandardCharsets.UTF_8);
                InputStream pixels = resource(".png")) {
            var json = JsonParser.parseReader(reader).getAsJsonObject();
            var characters = json.get("characters").getAsString();
            var advances = new float[characters.length()];
            for (int i = 0; i < advances.length; i++) advances[i] = json.getAsJsonArray("advances").get(i).getAsFloat();
            return new Atlas(characters, advances, json.get("cell").getAsInt(), json.get("columns").getAsInt(),
                    json.get("width").getAsInt(), json.get("height").getAsInt(), json.get("fontSize").getAsInt(),
                    NativeImage.read(pixels));
        } catch (IOException | RuntimeException failure) {
            LogManager.getLogger("gt_shanhai:loading").warn("Unable to prepare loading fonts", failure);
            return null;
        }
    }

    static ShanhaiLoadingFont get() {
        if (instance != null) return instance;
        if (prepared == null) prepared = CompletableFuture.supplyAsync(ShanhaiLoadingFont::prepare, Util.backgroundExecutor());
        var atlas = prepared.getNow(null);
        if (atlas != null) {
            long started = System.nanoTime();
            instance = new ShanhaiLoadingFont(atlas);
            ShanhaiLoadingProfiler.brandMilestone("brand.loading.font.upload", started, false);
        }
        return instance;
    }

    static void release() {
        if (instance != null) Minecraft.getInstance().getTextureManager().release(instance.texture);
        else if (prepared != null) prepared.thenAccept(atlas -> { if (atlas != null) atlas.pixels.close(); });
        instance = null;
        prepared = null;
    }

    private record Atlas(String characters, float[] advances, int cell, int columns, int width, int height,
                         int fontSize, NativeImage pixels) {}

    private static InputStream resource(String suffix) throws IOException {
        InputStream input = ShanhaiLoadingFont.class.getResourceAsStream(ROOT + suffix);
        if (input == null) throw new IOException(ROOT + suffix);
        return input;
    }

    float width(String text, float size) {
        Float cached = measured.get(text);
        if (cached != null) return cached * size / fontSize;
        float result = 0;
        for (int offset = 0; offset < text.length();) {
            int codepoint = text.codePointAt(offset);
            int index = index(codepoint);
            result += advances[index];
            offset += Character.charCount(codepoint);
        }
        if (measured.size() >= 160) measured.pollFirstEntry();
        measured.put(text, result);
        return result * size / fontSize;
    }

    void append(BufferBuilder buffer, String text, float x, float y, float size, int color, float pixelScaleX, float pixelScaleY) {
        float scale = size / fontSize;
        y = Math.round(y * pixelScaleY) / pixelScaleY;
        for (int offset = 0; offset < text.length();) {
            int codepoint = text.codePointAt(offset);
            int index = index(codepoint);
            if (codepoint != ' ') {
                float left = (index % columns) * cell / (float) width;
                float top = (index / columns) * cell / (float) height;
                float right = left + cell / (float) width;
                float bottom = top + cell / (float) height;
                float startX = Math.round(x * pixelScaleX) / pixelScaleX;
                float endX = startX + cell * scale;
                float endY = y + cell * scale;
                buffer.vertex(startX, endY, 0).uv(left, bottom).color(color).endVertex();
                buffer.vertex(endX, endY, 0).uv(right, bottom).color(color).endVertex();
                buffer.vertex(endX, y, 0).uv(right, top).color(color).endVertex();
                buffer.vertex(startX, y, 0).uv(left, top).color(color).endVertex();
            }
            x += advances[index] * scale;
            offset += Character.charCount(codepoint);
        }
    }

    private int index(int codepoint) {
        int index = characters.indexOf(codepoint);
        return index >= 0 ? index : characters.indexOf('?');
    }
}
