package com.dishanhai.gt_shanhai.client.gui.terminal;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

import java.awt.Font;
import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.Optional;
import java.util.function.IntPredicate;

/** Optional local Song face for announcement headings, resolved before measuring the text. */
public final class AnnouncementTypeface {
    static final ResourceLocation ID = new ResourceLocation("gt_shanhai", "announcement_serif");
    private static volatile Font bound;

    private AnnouncementTypeface() {}

    static void resourcesApplied(Object engine, MethodHandles.Lookup owner) {
        bound = null;
        for (String name : List.of("Noto Serif SC", "Noto Serif CJK SC", "Source Han Serif SC", "Songti SC", "SimSun")) {
            Font face = ChaosSystemFace.resolve(name);
            if (face == null) continue;
            if (ChaosModernUiFace.bind(engine, owner, ID, face, ignored -> {}) != null) {
                bound = face;
                return;
            }
        }
    }

    public static Component heading(Component source) {
        Font face = bound;
        if (face == null) return source;
        var font = Minecraft.getInstance().font;
        if (font == null || !font.getSplitter().getClass().getName().startsWith("icyllis.modernui.")) return source;
        try {
            return heading(source, face::canDisplay);
        } catch (RuntimeException | LinkageError | InternalError | java.awt.AWTError unavailable) {
            return source;
        }
    }

    // Keep the component tree, including translation arguments, links and explicit inline emphasis.
    // A mixed or incomplete face would change the heading's advances and wrapping.
    static Component heading(Component source, IntPredicate supported) {
        if (!Style.DEFAULT_FONT.equals(source.getStyle().getFont())) return source;
        var unsupported = source.visit((style, span) -> {
            if (style.isObfuscated() || !Style.DEFAULT_FONT.equals(style.getFont())) return Optional.of(true);
            for (int i = 0; i < span.length();) {
                int cp = span.codePointAt(i);
                if (!supported.test(cp)) return Optional.of(true);
                i += Character.charCount(cp);
            }
            return Optional.empty();
        }, Style.EMPTY);
        return unsupported.isPresent() ? source : source.copy().withStyle(style -> style.withFont(ID).withBold(false));
    }
}
