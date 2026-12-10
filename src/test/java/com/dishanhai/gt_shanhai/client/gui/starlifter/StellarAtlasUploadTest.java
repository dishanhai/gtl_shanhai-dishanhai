package com.dishanhai.gt_shanhai.client.gui.starlifter;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.InactiveProfiler;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.fail;

class StellarAtlasUploadTest {
    @Test
    void failedPriorReloadStageDiscardsOnlyHeapAtlasPixels() {
        byte[] svg = """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 16 16">
                  <rect width="16" height="16" fill="#123456"/>
                </svg>
                """.getBytes(StandardCharsets.UTF_8);
        var resources = (ResourceManager) Proxy.newProxyInstance(ResourceManager.class.getClassLoader(),
                new Class<?>[]{ResourceManager.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("open") && arguments[0] instanceof ResourceLocation) {
                        return new ByteArrayInputStream(svg);
                    }
                    throw new AssertionError(method.getName());
                });

        var error = new IllegalStateException("Earlier reload listener failed");
        var barrier = new PreparationBarrier() {
            @Override
            public <T> CompletableFuture<T> wait(T value) {
                var prepared = assertInstanceOf(StarLifterDossierArt.Prepared.class, value);
                assertInstanceOf(int[].class, prepared.image());
                assertEquals(1536 * 2752, prepared.image().length);
                assertEquals(0xffffffff, prepared.image()[1536 * 1536 + 1536 - 2]);
                return CompletableFuture.failedFuture(error);
            }
        };
        var art = new StarLifterDossierArt();
        var result = art.trackedReload(barrier, resources, InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE,
                Runnable::run, runnable -> fail("Apply must not run when the barrier fails"));
        assertSame(error, assertThrows(CompletionException.class, result::join).getCause());
        assertFalse(art.waiting());
        assertFalse(art.ready());
    }

    @Test
    void copiesArgbToNativeRgbaWithoutChangingCoordinatesOrAlpha() {
        int[] argb = {0x80123456, 0xffabcdef, 0x00000000, 0x11443322};
        try (var pixels = StellarAtlasUpload.copyArgb(2, 2, argb)) {
            assertEquals(0x80563412, pixels.getPixelRGBA(0, 0));
            assertEquals(0xffefcdab, pixels.getPixelRGBA(1, 0));
            assertEquals(0x00000000, pixels.getPixelRGBA(0, 1));
            assertEquals(0x11223344, pixels.getPixelRGBA(1, 1));
        }
    }

    @Test
    void rejectsMalformedDimensionsBeforeAllocatingNativeStorage() {
        assertThrows(IllegalArgumentException.class,
                () -> StellarAtlasUpload.copyArgb(3, 2, new int[5]));
        assertThrows(IllegalArgumentException.class,
                () -> StellarAtlasUpload.copyArgb(Integer.MAX_VALUE, Integer.MAX_VALUE, new int[1]));
    }
}
