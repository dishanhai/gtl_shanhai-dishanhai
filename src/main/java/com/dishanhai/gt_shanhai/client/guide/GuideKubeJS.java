package com.dishanhai.gt_shanhai.client.guide;

import com.dishanhai.uge.GuideId;
import com.dishanhai.uge.GuideResource;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.client.GenerateClientAssetsEventJS;
import dev.latvian.mods.kubejs.script.ScriptManager;
import dev.latvian.mods.rhino.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

/** Binding for the Forge 2001.6.5 client asset generation event. */
public final class GuideKubeJS {
    private static final Pattern LANGUAGE = Pattern.compile("[a-z]{2,3}_[a-z0-9]{2,8}");

    private GuideKubeJS() {}

    /** Add a versioned engineering archive through the existing client asset event. */
    public static void engineeringArchive(GenerateClientAssetsEventJS event, String id, JsonObject archive) {
        var asset = GuideId.parse(id);
        var extension = new JsonObject();
        extension.addProperty("schemaVersion", 1);
        extension.add("archive", archive.deepCopy());
        String path = "engineering/archives/" + asset.getPath();
        if (path.endsWith(".json")) path = path.substring(0, path.length() - 5);
        event.add(new ResourceLocation(asset.getNamespace(), path), extension);
    }

    public static void json(GenerateClientAssetsEventJS event, String id, String language, JsonObject content) {
        var document = GuideId.parse(id);
        var asset = content.deepCopy();
        asset.addProperty("id", id);
        asset.addProperty("schemaVersion", 1);
        String path = documentPath(document, language);
        event.add(new ResourceLocation(document.getNamespace(), path), asset);
        recordSource(event, document.getNamespace(), path + ".json", "json");
    }

    public static void markdown(GenerateClientAssetsEventJS event, String id, String language, String content) {
        var document = GuideId.parse(id);
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        String path = documentPath(document, language) + ".md";
        event.generator.add(new ResourceLocation(document.getNamespace(), path), () -> bytes);
        recordSource(event, document.getNamespace(), path, "markdown");
    }

    /** Register a standalone graph referenced by a guide component's src attribute. */
    public static void graph(GenerateClientAssetsEventJS event, String id, String graphId, String title, JsonObject definition) {
        var asset = GuideId.parse(id);
        if (!graphId.matches("[a-zA-Z0-9_-]{1,80}")) throw new IllegalArgumentException("Invalid graph id: " + graphId);
        var component = new JsonObject();
        component.addProperty("type", "uge:flowchart");
        component.addProperty("id", graphId);
        component.addProperty("title", title);
        component.add("graph", definition.deepCopy());
        String path = "guide/graphs/" + asset.getPath();
        if (path.endsWith(".json")) path = path.substring(0, path.length() - 5);
        event.add(new ResourceLocation(asset.getNamespace(), path), component);
        recordSource(event, asset.getNamespace(), path + ".json", "graph");
    }

    /** Register a vector asset through the same resource-pack priority and reload path as other guide media. */
    public static void svg(GenerateClientAssetsEventJS event, String id, String content) {
        var asset = GuideId.parse(id);
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > GuideResource.MAX_BYTES) throw new IllegalArgumentException("Guide SVG exceeds the source budget");
        String path = "guide/" + asset.getPath();
        if (!path.endsWith(".svg")) path += ".svg";
        event.generator.add(new ResourceLocation(asset.getNamespace(), path), () -> bytes);
        recordSource(event, asset.getNamespace(), path, "svg");
    }

    public static void patch(GenerateClientAssetsEventJS event, String id, String target, String language, JsonObject content) {
        var patch = GuideId.parse(id);
        var document = GuideId.parse(target);
        var asset = content.deepCopy();
        asset.addProperty("schemaVersion", 1);
        String path = "guide/patches/" + language(language) + "/" + document.getNamespace() + "/"
                + document.getPath() + "/" + patch.getPath().replace('/', '.');
        event.add(new ResourceLocation(patch.getNamespace(), path), asset);
        recordSource(event, patch.getNamespace(), path + ".json", "patch");
    }

    /** Client-visible registry identifiers. Dynamic recipe contents are resolved by the guide host. */
    public static List<String> registry(String kind, String namespace) {
        var registry = switch (kind) {
            case "item" -> ForgeRegistries.ITEMS;
            case "block" -> ForgeRegistries.BLOCKS;
            case "fluid" -> ForgeRegistries.FLUIDS;
            case "entity" -> ForgeRegistries.ENTITY_TYPES;
            default -> throw new IllegalArgumentException("Unknown guide registry " + kind);
        };
        return registry.getKeys().stream().filter(id -> id.getNamespace().equals(namespace))
                .sorted().map(ResourceLocation::toString).toList();
    }

    private static String documentPath(GuideId id, String language) {
        return "guide/documents/" + language(language) + "/" + id.getPath();
    }

    private static void recordSource(GenerateClientAssetsEventJS event, String namespace, String path, String method) {
        var record = new JsonObject();
        record.addProperty("event", "ClientEvents.highPriorityAssets");
        record.addProperty("entry", "GuideDocuments." + method);
        Context context = ScriptManager.getCurrentContext();
        if (context != null) {
            int[] line = new int[1];
            String script = Context.getSourcePositionFromStack(context, line);
            if (script != null) record.addProperty("script", script);
            if (line[0] > 0) record.addProperty("line", line[0]);
        }
        event.add(new ResourceLocation(namespace, "guide/generated_sources/" + path.substring("guide/".length())), record);
    }

    private static String language(String key) {
        if (!LANGUAGE.matcher(key).matches()) throw new IllegalArgumentException("Invalid guide language " + key);
        return key;
    }
}
