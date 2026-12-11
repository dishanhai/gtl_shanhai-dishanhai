package com.dishanhai.gt_shanhai.client.gui.terminal;

import java.awt.Font;
import java.lang.reflect.Array;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.client.gui.terminal.ChaosSystemFace.ID;

/**
 * Optional ModernUI text engine adapter.  It owns a single private alias, not the
 * selected/default font, a font file, a game pack, a GPU texture or a global registration.
 */
public final class ChaosModernUiFace {
    private static final String MOD = "icyllis.modernui.mc.ModernUIMod";
    private static final String ENGINE = "icyllis.modernui.mc.text.TextLayoutEngine";
    private static final String FONT_API = "icyllis.modernui.graphics.text.";
    private static final ThreadLocal<Boolean> drawingChaos = new ThreadLocal<>();
    private static final Binding VANILLA = new Binding(null, null, null);
    private static final Binding UNAVAILABLE = new Binding("", null, null);
    private static volatile Binding binding;
    // Exposed only during the one readiness check through the actual ModernUI alias lookup.
    private static volatile Binding probe;

    record Binding(String family, Object collection, Object[] faces) {
        boolean owns(Object face) {
            if (face != null && faces != null) for (Object match : faces) if (face == match) return true;
            return false;
        }
    }

    private ChaosModernUiFace() {}

    static synchronized void invalidate() { binding = null; }

    static boolean supports(Font localFace, boolean vanillaAttached) {
        Binding current = binding;
        if (current == null) current = bind(localFace);
        return current == VANILLA ? vanillaAttached : current.collection() != null;
    }

    private static synchronized Binding bind(Font localFace) {
        if (binding != null) return binding;
        Binding resolved = UNAVAILABLE;
        ClassLoader loader = ChaosModernUiFace.class.getClassLoader();
        try {
            Class<?> mod = Class.forName(MOD, false, loader);
            if (!Boolean.TRUE.equals(mod.getMethod("isTextEngineEnabled").invoke(null))) {
                resolved = VANILLA;
            } else {
                Class<?> engineClass = Class.forName(ENGINE, false, loader);
                Object engine = engineClass.getMethod("getInstance").invoke(null);
                if (engine != null) {
                    Binding candidate = candidate(loader, localFace.getFamily(Locale.ROOT));
                    // Signature/loader changes must not send user strings to the space-only pack alias.
                    if (candidate != null) {
                        probe = candidate;
                        try {
                            Object result = engineClass.getMethod("getFontCollection", ID.getClass()).invoke(engine, ID);
                            if (result == candidate.collection()) resolved = candidate;
                        } finally { probe = null; }
                    }
                }
            }
        } catch (ClassNotFoundException absent) {
            // An absent mod is vanilla; a missing type in an installed ModernUI is not.
            if (MOD.equals(absent.getMessage())) resolved = VANILLA;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError | InternalError | java.awt.AWTError unsupported) {
            // Keep that engine's default when this optional version or platform face is unusable.
        }
        binding = resolved;
        if (resolved == UNAVAILABLE) ChaosSystemFace.traceModernFallback();
        return resolved;
    }

    static Binding candidate(ClassLoader loader, String name) throws ReflectiveOperationException {
        Class<?> familyType = Class.forName(FONT_API + "FontFamily", false, loader);
        Object family = familyType.getMethod("getSystemFontWithAlias", String.class).invoke(null, name);
        if (family == null || !name.equalsIgnoreCase((String) familyType.getMethod("getFamilyName", Locale.class)
                .invoke(family, Locale.ROOT))) return null;
        Object families = Array.newInstance(familyType, 1);
        Array.set(families, 0, family);
        Class<?> collectionType = Class.forName(FONT_API + "FontCollection", false, loader);
        Object collection = collectionType.getConstructor(families.getClass()).newInstance(families);
        Object[] styles = new Object[4];
        var pick = familyType.getMethod("getClosestMatch", int.class);
        for (int i = 0; i < styles.length; i++) styles[i] = pick.invoke(family, i);
        return new Binding(name, collection, styles);
    }

    /** Normal ModernUI keys and operation stay entirely on its existing path. */
    public static Object forAlias(net.minecraft.resources.ResourceLocation id) {
        if (!ID.equals(id)) return null;
        Binding current = binding;
        if (current == null) current = probe;
        return current == null ? null : current.collection();
    }

    static boolean beginDraw() {
        if (!ChaosSystemFace.tracePending() || binding == null || binding.collection() == null ||
                drawingChaos.get() != null) return false;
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
