package com.dishanhai.gt_shanhai.client.gui.terminal;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

import java.awt.Font;
import java.util.Locale;
import java.util.Optional;
import java.util.function.IntPredicate;

/** Reads only the system font service. No font file path, font export or redistribution. */
public final class ChaosSystemFace {
    public static final ResourceLocation ID = new ResourceLocation("gt_shanhai", "chaos_local");
    static final int SCALE = 3;
    private static volatile Optional<Font> cached;
    private static volatile boolean attached;
    private static volatile int failureGeneration;
    public static boolean platformRequested() { return family(System.getProperty("os.name", "")) != null; }
    static int failureGeneration() { return failureGeneration; }
    static synchronized void metricsChanged() { failureGeneration++; }
    static synchronized void disable() {
        if (cached != null && cached.isEmpty()) return;
        cached=Optional.empty(); failureGeneration++;
    }
    private static final boolean TRACE = Boolean.getBoolean("gt_shanhai.terminal.trace");
    private static final java.util.concurrent.atomic.AtomicBoolean uploadReported = new java.util.concurrent.atomic.AtomicBoolean();
    public static void attached() {
        attached = true;
        if (TRACE) {
            uploadReported.set(false);
            org.apache.logging.log4j.LogManager.getLogger("gt_shanhai").info(
                "[CHAOS-FONT] stage=provider-attached alias=gt_shanhai:chaos_local");
        }
    }

    /** Opt-in evidence for this process/reload, never the character, text, player, username, or font path. */
    static void uploaded(Font face) {
        if (TRACE && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread() &&
                uploadReported.compareAndSet(false,true))
            org.apache.logging.log4j.LogManager.getLogger("gt_shanhai").info(
                "[CHAOS-FONT] stage=glyph-upload-returned family={} renderer=vanilla-atlas",face.getFamily(Locale.ROOT));
    }
    static boolean tracePending() { return TRACE && !uploadReported.get(); }
    static void traceModernGlyph(String family) {
        if (TRACE && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread() &&
                uploadReported.compareAndSet(false, true))
            org.apache.logging.log4j.LogManager.getLogger("gt_shanhai").info(
                "[CHAOS-FONT] stage=atlas-glyph-returned family={} renderer=modernui scope=chaos", family);
    }
    static void traceModernBound(String family, String source) {
        if (TRACE) {
            uploadReported.set(false);
            org.apache.logging.log4j.LogManager.getLogger("gt_shanhai").info(
                "[CHAOS-FONT] stage=alias-readback-confirmed family={} renderer=modernui scope=chaos source={}", family, source);
        }
    }
    static void traceModernFallback(String reason) {
        if (TRACE) org.apache.logging.log4j.LogManager.getLogger("gt_shanhai").info(
            "[CHAOS-FONT] stage=default-fallback renderer=modernui scope=chaos reason={}", reason);
    }
    private ChaosSystemFace() {}

    static String family(String os) {
        String name = os.toLowerCase(Locale.ROOT);
        if (name.startsWith("windows")) return "Microsoft YaHei";
        if (name.startsWith("mac") || name.equals("darwin")) return "PingFang SC";
        return null;
    }

    // Do not enumerate every face or accept Java's silent substitution of Dialog.
    static Font resolve(String family) {
        if (family == null) return null;
        try {
            Font font = new Font(family, Font.PLAIN, 10 * SCALE);
            return family.equalsIgnoreCase(font.getFamily(Locale.ROOT)) ? font : null;
        } catch (RuntimeException | LinkageError | InternalError | java.awt.AWTError unavailable) {
            return null;
        }
    }

    static synchronized void invalidate() {
        cached = null;
        if (TRACE) uploadReported.set(false);
    }
    static Font current() {
        Optional<Font> value = cached;
        if (value == null) synchronized (ChaosSystemFace.class) {
            value = cached;
            if (value == null) cached = value = Optional.ofNullable(resolve(family(System.getProperty("os.name", ""))));
        }
        return value.orElse(null);
    }

    static Component style(Component source, boolean strong, boolean modernRenderer) {
        Font f = platformRequested() ? current() : null;
        if (f == null || !ChaosModernUiFace.supports(modernRenderer, attached)) return strong ? source.copy().withStyle(s -> s.withBold(true)) : source;
        try {
            return style(source,strong,f::canDisplay);
        } catch (RuntimeException | LinkageError | InternalError | java.awt.AWTError unavailable) {
            disable();
            return strong ? source.copy().withStyle(s -> s.withBold(true)) : source;
        }
    }

    // Preserve explicit icon/mod faces, rich span style, translation and vanilla bidi ordering.
    // Missing glyphs go to the *actual* minecraft:default rather than an emulated replacement glyph.
    static Component style(Component source, boolean strong, IntPredicate supported) {
        var out = Component.empty();
        source.visit((original, span) -> {
            Style base = strong ? original.withBold(true) : original;
            if (original.isObfuscated() || !original.getFont().equals(Style.DEFAULT_FONT)) {
                out.append(Component.literal(span).setStyle(original));
                return Optional.empty();
            }
            int start = 0;
            Style previous = null;
            for (int off = 0; off < span.length();) {
                int codePoint = span.codePointAt(off);
                Style use = supported.test(codePoint) && !Character.isISOControl(codePoint) ? base.withFont(ID) : base;
                if (previous != null && !previous.equals(use)) {
                    out.append(Component.literal(span.substring(start, off)).setStyle(previous));
                    start = off;
                }
                previous = use;
                off += Character.charCount(codePoint);
            }
            if (previous != null) out.append(Component.literal(span.substring(start)).setStyle(previous));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }
}
