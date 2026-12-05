package com.dishanhai.gt_shanhai.common.recipe;

import com.dishanhai.gt_shanhai.api.pack.RuntimeAssetPack;
import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinaryArchive;
import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinarySchema;
import com.google.gson.JsonObject;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraftforge.event.AddPackFindersEvent;

import java.io.ByteArrayInputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.stream.Collectors;

/** Supplies built-in recipes at their original resource IDs beneath external and generated packs. */
public final class EmbeddedRecipeResources extends AbstractPackResources {
    private static final String ID = "gt_shanhai_recipe_binary";
    private static final String FILE = "/data/gt_shanhai/recipe_binary/recipes.bin";
    private static final String MIGRATED_IDS = "/data/gt_shanhai/recipe_binary/migrated-kubejs-ids.txt";
    private final RecipeBinaryArchive archive;
    private final Set<String> namespaces;

    private EmbeddedRecipeResources(String id, RecipeBinaryArchive archive) {
        super(id, true);
        this.archive = archive;
        namespaces = archive.records().stream().map(record -> new ResourceLocation(record.id()).getNamespace())
                .collect(Collectors.toUnmodifiableSet());
    }

    public static void addPack(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA || !RuntimeAssetPack.hasBinary(FILE)) return;
        var title = Component.literal("GTSH built-in binary recipes");
        var metadata = new Pack.Info(title, SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA),
                FeatureFlagSet.of());
        event.addRepositorySource(accept -> accept.accept(Pack.create(ID, title, true,
                id -> new EmbeddedRecipeResources(id, Data.ARCHIVE), metadata,
                PackType.SERVER_DATA, Pack.Position.BOTTOM, true, PackSource.BUILT_IN)));
    }

    JsonObject read(ResourceLocation id) throws IOException {
        return archive.read(archive.find(id.toString()));
    }

    public static Set<String> migratedKubeJsRecipeIds() {
        return MigratedIds.IDS;
    }

    @Override public IoSupplier<InputStream> getRootResource(String... path) { return null; }

    @Override public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        if (type != PackType.SERVER_DATA || !namespaces.contains(id.getNamespace())) return null;
        String path = id.getPath();
        if (!path.startsWith("recipes/") || !path.endsWith(".json")) return null;
        var entry = archive.find(id.getNamespace() + ":" + path.substring(8, path.length() - 5));
        return entry == null ? null : () -> new RecipeStream(archive, entry);
    }

    @Override public void listResources(PackType type, String namespace, String directory, ResourceOutput out) {
        if (type != PackType.SERVER_DATA || !namespaces.contains(namespace)) return;
        String prefix = directory.isEmpty() || directory.endsWith("/") ? directory : directory + "/";
        if (!"recipes/".startsWith(prefix) && !prefix.startsWith("recipes/")) return;
        for (var record : archive.records()) {
            var path = new ResourceLocation(record.origin());
            if (path.getNamespace().equals(namespace) && path.getPath().startsWith(prefix))
                out.accept(path, () -> new RecipeStream(archive, record));
        }
    }

    @Override public Set<String> getNamespaces(PackType type) {
        return type == PackType.SERVER_DATA ? namespaces : Set.of();
    }

    @Override public void close() {}

    private static class Data {
        private static final RecipeBinaryArchive ARCHIVE = read();

        private static RecipeBinaryArchive read() {
            try (var input = RuntimeAssetPack.openBinary(FILE)) {
                return RecipeBinaryArchive.decode(RecipeBinaryArchive.readBytes(input), RecipeBinarySchema.ADAPTER);
            } catch (IOException error) {
                throw new UncheckedIOException("Could not read bundled GTSH recipes", error);
            }
        }
    }

    private static class MigratedIds {
        private static final Set<String> IDS = read();

        private static Set<String> read() {
            var input = EmbeddedRecipeResources.class.getResourceAsStream(MIGRATED_IDS);
            if (input == null) return Set.of();
            try (var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
                return reader.lines().collect(Collectors.toUnmodifiableSet());
            } catch (IOException error) {
                throw new UncheckedIOException("Could not read the GTSH migrated KubeJS recipe list", error);
            }
        }
    }

    /** The standard loader decodes the tree directly. Other consumers can still read native JSON. */
    private static final class RecipeStream extends InputStream {
        private final RecipeBinaryArchive archive;
        private final RecipeBinaryArchive.Record record;
        private ByteArrayInputStream json;

        private RecipeStream(RecipeBinaryArchive archive, RecipeBinaryArchive.Record record) {
            this.archive = archive;
            this.record = record;
        }

        private ByteArrayInputStream json() throws IOException {
            if (json == null) json = new ByteArrayInputStream(archive.read(record).toString().getBytes(StandardCharsets.UTF_8));
            return json;
        }

        @Override public int read() throws IOException { return json().read(); }
        @Override public int read(byte[] target, int offset, int len) throws IOException { return json().read(target, offset, len); }
    }
}
