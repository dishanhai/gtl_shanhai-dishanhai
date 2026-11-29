package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.api.pack.DynamicDataNamespaceIndex;
import com.gregtechceu.gtceu.data.pack.GTDynamicDataPack;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

@Mixin(value = GTDynamicDataPack.class, remap = false)
public abstract class ShanhaiLoadingDataPackMixin {
    @Shadow @Final protected static Map<ResourceLocation, byte[]> DATA;
    @Unique private static final DynamicDataNamespaceIndex SHANHAI_INDEX = new DynamicDataNamespaceIndex();

    @Inject(method = "clearServer", at = @At("RETURN"), remap = false)
    private static void shanhai$clearIndex(CallbackInfo ci) {
        SHANHAI_INDEX.clear();
    }

    @Inject(method = {"getNamespaces", "m_5698_"}, at = @At("RETURN"), cancellable = true, remap = false)
    private void shanhai$namespaces(PackType type, CallbackInfoReturnable<Set<String>> cir) {
        if (type != PackType.SERVER_DATA) return;
        Set<String> namespaces = new HashSet<>(cir.getReturnValue());
        namespaces.addAll(SHANHAI_INDEX.namespaces(DATA.keySet()));
        cir.setReturnValue(namespaces);
    }

    @WrapOperation(method = {"listResources", "m_8031_"}, at = @At(value = "INVOKE",
            target = "Ljava/util/Set;stream()Ljava/util/stream/Stream;", remap = false), remap = false)
    private Stream<ResourceLocation> shanhai$namespace(Set<ResourceLocation> resources,
            Operation<Stream<ResourceLocation>> original, PackType type, String namespace, String path,
            PackResources.ResourceOutput resourceOutput) {
        // GTCEu still applies its own path filter and reads the current bytes from DATA.
        return SHANHAI_INDEX.resources(resources, namespace).stream();
    }
}
