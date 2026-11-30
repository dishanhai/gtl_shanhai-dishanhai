package com.dishanhai.uge.neoforge;

import com.dishanhai.uge.GuideId;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.generator.KubeAssetGenerator;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.BindingRegistry;
import dev.latvian.mods.kubejs.script.ScriptType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.regex.Pattern;

/** KubeJS 7 discovers this adapter only when that mod is loaded. */
public final class GuideKubeJSNeo implements KubeJSPlugin {
    private static final Pattern LANGUAGE = Pattern.compile("[a-z]{2,3}_[a-z0-9]{2,8}");

    @Override
    public void registerBindings(BindingRegistry bindings) {
        if (bindings.type() == ScriptType.CLIENT) bindings.add("GuideDocuments", new Documents());
    }

    public static final class Documents {
        public void json(KubeAssetGenerator event, String id, String locale, JsonObject content) {
            var document = GuideId.parse(id);
            var output = content.deepCopy();
            output.addProperty("id", id);
            output.addProperty("schemaVersion", 1);
            String path = documentPath(document, locale) + ".json";
            event.json(ResourceLocation.fromNamespaceAndPath(document.getNamespace(), path), output);
            record(event, document.getNamespace(), path, "json");
        }

        public void markdown(KubeAssetGenerator event, String id, String locale, String content) {
            var document = GuideId.parse(id);
            String path = documentPath(document, locale) + ".md";
            event.text(ResourceLocation.fromNamespaceAndPath(document.getNamespace(), path), content);
            record(event, document.getNamespace(), path, "markdown");
        }

        public void patch(KubeAssetGenerator event, String id, String target, String locale, JsonObject content) {
            var patch = GuideId.parse(id);
            var document = GuideId.parse(target);
            var output = content.deepCopy();
            output.addProperty("schemaVersion", 1);
            String path = "guide/patches/" + language(locale) + "/" + document.getNamespace() + "/"
                    + document.getPath() + "/" + patch.getPath().replace('/', '.') + ".json";
            event.json(ResourceLocation.fromNamespaceAndPath(patch.getNamespace(), path), output);
            record(event, patch.getNamespace(), path, "patch");
        }

        public List<String> registry(String kind, String namespace) {
            var registry = switch (kind) {
                case "item" -> BuiltInRegistries.ITEM;
                case "block" -> BuiltInRegistries.BLOCK;
                case "fluid" -> BuiltInRegistries.FLUID;
                case "entity" -> BuiltInRegistries.ENTITY_TYPE;
                default -> throw new IllegalArgumentException("Unknown guide registry " + kind);
            };
            return registry.keySet().stream().filter(id -> id.getNamespace().equals(namespace))
                    .sorted().map(ResourceLocation::toString).toList();
        }
    }

    private static String documentPath(GuideId id, String locale) {
        return "guide/documents/" + language(locale) + "/" + id.getPath();
    }

    private static String language(String value) {
        if (!LANGUAGE.matcher(value).matches()) throw new IllegalArgumentException("Invalid guide language " + value);
        return value;
    }

    private static void record(KubeAssetGenerator event, String namespace, String path, String method) {
        var info = new JsonObject();
        info.addProperty("event", "ClientEvents.generateAssets");
        info.addProperty("entry", "GuideDocuments." + method);
        event.json(ResourceLocation.fromNamespaceAndPath(namespace,
                "guide/generated_sources/" + path.substring("guide/".length()) + ".json"), info);
    }
}
