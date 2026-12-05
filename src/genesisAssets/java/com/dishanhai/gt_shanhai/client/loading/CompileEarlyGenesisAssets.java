// Author: dishanhai
package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.api.pack.TextAssetBinary;
import com.google.gson.JsonParser;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Packages the same content for Forge's separate early service module. */
public final class CompileEarlyGenesisAssets {
    private CompileEarlyGenesisAssets() {}

    public static void main(String[] args) throws IOException {
        Path root = Files.createDirectories(Path.of(args[0]).resolve("early_genesis"));
        String palette = GenesisTheme.shader("#version 150\n");
        Files.writeString(root.resolve("palette.glsl"), palette.substring(palette.indexOf('\n') + 1));
        float[] vertices = GenesisMark.load();
        try (var out = new DataOutputStream(Files.newOutputStream(root.resolve("mark.bin")))) {
            out.writeInt(GenesisMark.STRIDE);
            out.writeInt(vertices.length);
            for (float value : vertices) out.writeFloat(value);
        }
        Files.writeString(root.resolve("mark.vsh"), shader("mark.vsh"));
        Files.writeString(root.resolve("mark.fsh"), GenesisTheme.shader(shader("mark.fsh")));
        Files.writeString(root.resolve("screen.vsh"), shader("screen.vsh"));
        Files.writeString(root.resolve("screen.fsh"),
                GenesisTheme.screenShader(shader("screen.fsh"), shader("emblem.glsl")));
        String atlas = "/assets/gt_shanhai/textures/gui/loading/shanhai_loading_font";
        try (var font = CompileEarlyGenesisAssets.class.getResourceAsStream(atlas + ".png");
             var metadata = CompileEarlyGenesisAssets.class.getResourceAsStream(atlas + ".json");
             var out = new DataOutputStream(Files.newOutputStream(root.resolve("font.bin")))) {
            if (font == null || metadata == null) throw new IOException("Missing Genesis glyph atlas");
            Files.copy(font, root.resolve("font.png"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            var json = JsonParser.parseReader(new InputStreamReader(metadata, StandardCharsets.UTF_8)).getAsJsonObject();
            out.writeInt(json.get("cell").getAsInt());
            out.writeInt(json.get("columns").getAsInt());
            out.writeInt(json.get("fontSize").getAsInt());
            out.writeUTF(json.get("characters").getAsString());
            for (var advance : json.getAsJsonArray("advances")) out.writeFloat(advance.getAsFloat());
        }
        Map<String, byte[]> languages;
        try (var archive = CompileEarlyGenesisAssets.class.getResourceAsStream("/assets/gt_shanhai/text_binary/lang.bin")) {
            if (archive == null) throw new IOException("Missing GTSH language archive for early Genesis");
            languages = TextAssetBinary.read(archive, TextAssetBinary.LANG);
        }
        for (String locale : new String[]{"en_us", "zh_cn", "zh_tw"}) {
            var labels = languages.get("lang/" + locale + ".json");
            if (labels == null) throw new IOException("Missing Genesis language " + locale);
            var json = JsonParser.parseString(new String(labels, StandardCharsets.UTF_8)).getAsJsonObject();
            try (var out = new DataOutputStream(Files.newOutputStream(root.resolve(locale + ".bin")))) {
                for (String key : new String[]{"gt_shanhai.engineering.organization.uug",
                        "gt_shanhai.engineering.organization.uug.secondary", "gui.gt_shanhai.loading.brand.era",
                        "gui.gt_shanhai.loading.brand.creed", "gui.gt_shanhai.loading.brand.genesis"})
                    out.writeUTF(json.get(key).getAsString());
            }
        }
    }

    private static String shader(String name) throws IOException {
        try (var input = CompileEarlyGenesisAssets.class.getResourceAsStream(GenesisTheme.SHADERS + name)) {
            if (input == null) throw new IOException("Missing Genesis shader " + name);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
