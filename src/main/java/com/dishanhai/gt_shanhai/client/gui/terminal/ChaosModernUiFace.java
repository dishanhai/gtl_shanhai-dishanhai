package com.dishanhai.gt_shanhai.client.gui.terminal;

import java.awt.Font;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;

import static com.dishanhai.gt_shanhai.client.gui.terminal.ChaosSystemFace.ID;

/** Registers scoped local faces through the active ModernUI engine at its own reload boundary. */
public final class ChaosModernUiFace {
    private static final String FONT_API = "icyllis.modernui.graphics.text.";
    private static final ThreadLocal<Boolean> drawingChaos = new ThreadLocal<>();
    private static volatile Binding binding;
    private static volatile boolean engineObserved;
    private static final java.util.concurrent.atomic.AtomicBoolean hookReported = new java.util.concurrent.atomic.AtomicBoolean();

    record Binding(String family, Object collection, Object[] faces, String source) {
        boolean owns(Object face) {
            if (face != null) for (Object match : faces) if (face == match) return true;
            return false;
        }
    }

    private ChaosModernUiFace() {}

    static boolean supports(boolean modernRenderer, boolean vanillaAttached) {
        if (!modernRenderer) return vanillaAttached;
        if (!engineObserved && ChaosSystemFace.tracePending() && hookReported.compareAndSet(false, true))
            ChaosSystemFace.traceModernFallback("engine-resource-hook-not-observed");
        return binding != null;
    }

    /**
     * Called by woven TextLayoutEngine, after it has loaded the real font table. Use
     * that exact engine and its ordinary class lookup (no opens, no reflective singleton,
     * no early bootstrap, no broader access). A resource reload replaces the alias afresh.
     */
    public static void resourcesApplied(Object engine, MethodHandles.Lookup owner) {
        AnnouncementTypeface.resourcesApplied(engine, owner);
        if (!ChaosSystemFace.platformRequested()) return;
        engineObserved = true;
        binding = null;
        var face = ChaosSystemFace.current();
        if (face == null) {
            ChaosSystemFace.traceModernFallback("system-family-unavailable");
            ChaosSystemFace.metricsChanged();
            return;
        }

        try {
            binding = bind(engine, owner, ID, face, ChaosSystemFace::traceModernFallback);
            if (binding != null) ChaosSystemFace.traceModernBound(binding.family(), binding.source());
        } finally {
            ChaosSystemFace.metricsChanged();
        }
    }

    static Binding bind(Object engine, MethodHandles.Lookup owner, ResourceLocation alias, Font face,
                        Consumer<String> fallback) {
        String stage = "system-font-collection";
        try {
            var candidate = candidate(owner, face);
            if (candidate == null) {
                fallback.accept("exact-family-not-in-engine");
                return null;
            }

            stage = "engine-font-table";
            var getter = owner.unreflectGetter(owner.lookupClass().getDeclaredField("mFontCollections"));
            Object value = getter.invoke(engine);
            if (!(value instanceof Map<?, ?>)) {
                fallback.accept("engine-font-table-type");
                return null;
            }
            @SuppressWarnings("unchecked") var table = (Map<ResourceLocation, Object>)value;

            stage = "engine-alias-lookup";
            var lookup = owner.findVirtual(owner.lookupClass(), "getFontCollection",
                    MethodType.methodType(candidate.collection().getClass(), ResourceLocation.class));
            stage = "alias-write-or-verify";
            if (!writeAndVerify(table, alias, candidate.collection(), () -> {
                try { return lookup.invoke(engine, alias); }
                catch (Throwable unavailable) { throw unchecked(unavailable); }
            })) {
                fallback.accept("engine-alias-readback-mismatch");
                return null;
            }
            return candidate;
        } catch (Throwable unavailable) {
            var exception = unchecked(unavailable);
            // Report the stage and exception kind, never message/stack/path/player data.
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            fallback.accept(stage + "-" + cause.getClass().getSimpleName());
            return null;
        }
    }

    private static RuntimeException unchecked(Throwable t) {
        if (t instanceof Error fatal && !(fatal instanceof LinkageError ||
                fatal instanceof InternalError || fatal instanceof java.awt.AWTError)) throw fatal;
        return t instanceof RuntimeException ex ? ex : new IllegalStateException(t);
    }

    // Leave the pre-existing entry exactly as it was if the real engine cannot consume ours.
    static boolean writeAndVerify(Map<ResourceLocation, Object> table, Object collection, Supplier<Object> actual) {
        return writeAndVerify(table, ID, collection, actual);
    }

    static boolean writeAndVerify(Map<ResourceLocation, Object> table, ResourceLocation alias,
                                  Object collection, Supplier<Object> actual) {
        Object original = table.put(alias, collection);
        boolean retained = false;
        try {
            retained = actual.get() == collection;
            return retained;
        } finally {
            if (!retained) {
                if (original == null) table.remove(alias);
                else table.put(alias, original);
            }
        }
    }

    static Binding candidate(MethodHandles.Lookup owner, Font localFace) throws Throwable {
        var loader = owner.lookupClass().getClassLoader();
        Class<?> familyType = Class.forName(FONT_API + "FontFamily", false, loader);
        String name = localFace.getFamily(Locale.ROOT);
        var getFamily = owner.findStatic(familyType, "getSystemFontWithAlias", MethodType.methodType(familyType, String.class));
        Object family = getFamily.invoke(name);
        var familyName = owner.findVirtual(familyType, "getFamilyName", MethodType.methodType(String.class, Locale.class));
        String source = "engine-system-registry";
        if (family == null || !name.equalsIgnoreCase((String)familyName.invoke(family, Locale.ROOT))) {
            family = wrapExactSystemFamily(owner, familyType, localFace);
            source = "java2d-exact";
        }
        if (!name.equalsIgnoreCase((String)familyName.invoke(family, Locale.ROOT))) return null;

        Object families = Array.newInstance(familyType, 1);
        Array.set(families, 0, family);
        Class<?> collectionType = Class.forName(FONT_API + "FontCollection", false, loader);
        Object collection = owner.findConstructor(collectionType, MethodType.methodType(void.class, families.getClass()))
                .asFixedArity().invoke(families);
        Object[] styles = new Object[4];
        Class<?> fontType = Class.forName(FONT_API + "Font", false, loader);
        var pick = owner.findVirtual(familyType, "getClosestMatch", MethodType.methodType(fontType, int.class));
        for (int i = 0; i < styles.length; i++) styles[i] = pick.invoke(family, i);
        return new Binding(name, collection, styles, source);
    }

    // ModernUI's internal non-registering AWT constructor builds the four OutlineFont matches.
    // The lookup here originates inside the same ModernUI module; no add-opens, font path,
    // file I/O, resource-pack copy, font-family substitution, or global registry edit.
    static Object wrapExactSystemFamily(MethodHandles.Lookup owner, Class<?> familyType, Font localFace) throws Throwable {
        return MethodHandles.privateLookupIn(familyType, owner)
                .findConstructor(familyType, MethodType.methodType(void.class, Font.class, boolean.class))
                .invoke(localFace, false);
    }

    static boolean beginDraw() {
        if (!ChaosSystemFace.tracePending() || binding == null || drawingChaos.get() != null) return false;
        drawingChaos.set(Boolean.TRUE);
        return true;
    }

    static void endDraw(boolean entered) { if (entered) drawingChaos.remove(); }

    /** Called after ModernUI returned a non-null atlas glyph on an actual Chaos draw. */
    public static void atlasGlyphReturned(Object face) {
        if (!ChaosSystemFace.tracePending() || drawingChaos.get() == null) return;
        Binding current = binding;
        if (current != null && current.owns(face)) ChaosSystemFace.traceModernGlyph(current.family());
    }
}
