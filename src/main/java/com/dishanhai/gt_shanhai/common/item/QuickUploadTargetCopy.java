package com.dishanhai.gt_shanhai.common.item;

import appeng.api.stacks.AEItemKey;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.gtlcore.gtlcore.integration.ae2.pattern.PatternQuickUploadService.Target;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

/** Keep the complete source address, including the sided provider introduced by Core 1.2.3.4. */
final class QuickUploadTargetCopy {
    private static final Constructor<Target> CTOR;
    private static final Method PROVIDER;
    static {
        Class<?>[] fields = { ResourceKey.class, BlockPos.class, Component.class, ResourceLocation.class,
                Component.class, AEItemKey.class, ResourceLocation.class, List.class };
        try {
            Method provider;
            try {
                provider = Target.class.getMethod("provider");
            } catch (NoSuchMethodException legacy) {
                provider = null;
            }
            if (provider != null) {
                fields = Arrays.copyOf(fields, fields.length + 1);
                fields[fields.length - 1] = provider.getReturnType();
            }
            PROVIDER = provider;
            CTOR = Target.class.getConstructor(fields);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private QuickUploadTargetCopy() {}

    static Target of(Target source, BlockPos pos, ResourceLocation recipeType, Component name, List<BlockPos> positions) {
        Object[] values = {source.levelKey(), pos, source.targetName(), recipeType, name,
                source.targetIcon(), source.targetMachineId(), positions};
        try {
            if (PROVIDER != null) {
                values = Arrays.copyOf(values, values.length + 1);
                values[values.length - 1] = PROVIDER.invoke(source);
            }
            return CTOR.newInstance(values);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot copy GTLCore quick-upload target", e);
        }
    }
}
