package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

/** Allocate native atlas storage only after the reload barrier has allowed apply to run. */
public final class StellarAtlasUpload {
    private StellarAtlasUpload() {}

    public static void register(TextureManager textures, ResourceLocation atlas, int width, int height, int[] argb) {
        NativeImage pixels = copyArgb(width, height, argb);
        DynamicTexture texture = null;
        boolean registered = false;
        try {
            texture = new DynamicTexture(pixels);
            texture.setFilter(true, false);
            textures.register(atlas, texture);
            registered = true;
        } finally {
            if (!registered) {
                if (texture == null) pixels.close();
                else texture.close();
            }
        }
    }

    static NativeImage copyArgb(int width, int height, int[] argb) {
        if (width <= 0 || height <= 0 || (long) width * height != argb.length) {
            throw new IllegalArgumentException("Atlas pixel count does not match its dimensions");
        }
        NativeImage pixels = new NativeImage(width, height, false);
        boolean copied = false;
        try {
            int index = 0;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int color = argb[index++];
                    pixels.setPixelRGBA(x, y, color & 0xff00ff00 | (color & 255) << 16 | color >>> 16 & 255);
                }
            }
            copied = true;
            return pixels;
        } finally {
            if (!copied) pixels.close();
        }
    }
}
