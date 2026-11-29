package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import net.minecraft.network.chat.Component;

/** Localized manufacturer identity shared by the engineering surfaces. */
public final class UuhiIdentity {
    private static final String KEY = "gt_shanhai.uuhi.";

    public enum Scale { FULL, STANDARD, COMPACT, MICRO }

    private UuhiIdentity() {}

    public static Component name() { return BrandRegistry.STELLAR.label(); }
    public static Component division() { return BrandRegistry.STELLAR.label(); }
    public static Component signature() { return BrandRegistry.STELLAR.affiliation(); }
    public static Component motto() { return text("motto"); }

    public static Component text(String key) {
        return Component.translatable(KEY + key);
    }

    public static Component wordmark(Scale scale) {
        return switch (scale) {
            case FULL -> name();
            case STANDARD -> division();
            case COMPACT, MICRO -> Component.literal(BrandRegistry.STELLAR.getCode());
        };
    }
}
