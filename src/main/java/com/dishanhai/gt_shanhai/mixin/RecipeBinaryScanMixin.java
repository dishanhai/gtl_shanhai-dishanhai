package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.recipe.ForgeRecipeBinaryLoader;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.Map;

/** Leaves Forge's winner enumeration, exception handling and output map in place. */
@Mixin(value = SimpleJsonResourceReloadListener.class, remap = false)
public abstract class RecipeBinaryScanMixin {
    @Unique private static final String SCAN = "(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/lang/String;Lcom/google/gson/Gson;Ljava/util/Map;)V";
    @Unique private static final ThreadLocal<ForgeRecipeBinaryLoader> gtsh$scan = new ThreadLocal<>();

    @WrapMethod(method = {"scanDirectory" + SCAN, "m_278771_" + SCAN}, remap = false)
    private static void gtsh$scan(ResourceManager manager, String directory, Gson gson,
            Map<ResourceLocation, JsonElement> output, Operation<Void> original) {
        if (!directory.equals("recipes") || (!ForgeRecipeBinaryLoader.ENABLED && !ForgeRecipeBinaryLoader.PROFILE)) {
            original.call(manager, directory, gson, output);
            return;
        }
        var previous = gtsh$scan.get();
        var load = new ForgeRecipeBinaryLoader();
        gtsh$scan.set(load);
        try {
            original.call(manager, directory, gson, output);
            load.finish(output.size());
        } finally {
            if (previous == null) gtsh$scan.remove();
            else gtsh$scan.set(previous);
        }
    }

    @WrapOperation(method = {"scanDirectory" + SCAN, "m_278771_" + SCAN}, at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/resources/FileToIdConverter;listMatchingResources(Lnet/minecraft/server/packs/resources/ResourceManager;)Ljava/util/Map;"),
            @At(value = "INVOKE", target = "Lnet/minecraft/resources/FileToIdConverter;m_247457_(Lnet/minecraft/server/packs/resources/ResourceManager;)Ljava/util/Map;")}, remap = false, require = 1)
    private static Map<ResourceLocation, Resource> gtsh$enumerate(FileToIdConverter converter, ResourceManager manager,
            Operation<Map<ResourceLocation, Resource>> original) {
        var load = gtsh$scan.get();
        if (load == null) return original.call(converter, manager);
        long started = System.nanoTime();
        try {
            return original.call(converter, manager);
        } finally {
            load.enumerationNanos += System.nanoTime() - started;
        }
    }

    @WrapOperation(method = {"scanDirectory" + SCAN, "m_278771_" + SCAN}, at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/Resource;openAsReader()Ljava/io/BufferedReader;"),
            @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/Resource;m_215508_()Ljava/io/BufferedReader;")}, remap = false, require = 1)
    private static BufferedReader gtsh$open(Resource resource, Operation<BufferedReader> original) {
        var load = gtsh$scan.get();
        if (load == null || !ForgeRecipeBinaryLoader.PROFILE) return original.call(resource);
        long started = System.nanoTime();
        try {
            return original.call(resource);
        } finally {
            load.openNanos += System.nanoTime() - started;
        }
    }

    @WrapOperation(method = {"scanDirectory" + SCAN, "m_278771_" + SCAN}, at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/util/GsonHelper;fromJson(Lcom/google/gson/Gson;Ljava/io/Reader;Ljava/lang/Class;)Ljava/lang/Object;"),
            @At(value = "INVOKE", target = "Lnet/minecraft/util/GsonHelper;m_13776_(Lcom/google/gson/Gson;Ljava/io/Reader;Ljava/lang/Class;)Ljava/lang/Object;")}, remap = false, require = 1)
    private static Object gtsh$read(Gson gson, Reader reader, Class<?> type, Operation<Object> original,
            @Local(index = 6) Map.Entry<ResourceLocation, Resource> resource, @Local(index = 8) ResourceLocation id) throws IOException {
        var load = gtsh$scan.get();
        if (load == null || type != JsonElement.class) return original.call(gson, reader, type);
        return load.read(resource.getValue(), resource.getKey(), id, reader, input -> (JsonElement) original.call(gson, input, type));
    }
}
