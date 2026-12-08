package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;

import java.lang.reflect.Field;
import java.util.BitSet;
import java.util.List;

/** The 1.20.1 render-thread toast manager offers no public layout metrics. Observe only, never change a toast. */
final class StellarNativeNotice {
    private static final Field SLOTS = access(ToastComponent.class, "occupiedSlots", "f_242998_");
    private static final Field VISIBLE = access(ToastComponent.class, "visible", "f_94915_");
    private static final ClassValue<Field> TOAST = new ClassValue<>() {
        @Override protected Field computeValue(Class<?> type) { return access(type, "toast", "f_94931_"); }
    };

    private static Field access(Class<?> type, String mapped, String runtime) {
        try {
            Field f;
            try { f = type.getDeclaredField(mapped); } catch (NoSuchFieldException ignored) { f = type.getDeclaredField(runtime); }
            return f.trySetAccessible() ? f : null;
        } catch (ReflectiveOperationException | SecurityException ignored) { return null; }
    }

    /** (width << 8) | height of the top-right footprint in GUI pixels. Zero when nothing is shown. */
    static int size(ToastComponent manager) {
        try {
            int rows = SLOTS == null ? 5 : ((BitSet) SLOTS.get(manager)).length();
            if (rows == 0) return 0;
            int width = 160;
            if (VISIBLE != null) for (Object entry : (List<?>) VISIBLE.get(manager)) {
                Field f = TOAST.get(entry.getClass());
                if (f != null) width = Math.max(width, ((Toast) f.get(entry)).width());
            }
            return (Math.min(width, 32767) << 8) | (Math.min(5, rows) * 32);
        } catch (ReflectiveOperationException | ClassCastException ignored) { return (160 << 8) | 160; }
    }

    private StellarNativeNotice() {}
}
