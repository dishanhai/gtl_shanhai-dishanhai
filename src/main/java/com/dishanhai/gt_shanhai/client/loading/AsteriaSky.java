package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

import java.io.IOException;
import java.util.List;

/** The terminal and loading pass share scene selection and the original WebGL plates. */
public final class AsteriaSky {
    static final String ROOT = "shaders/loading/asteria/";
    static final List<String> VIEWS = List.of("copper", "eclipse", "aurora", "spiral",
            "parallax", "nebula", "limb", "accretion");

    private AsteriaSky() {}

    public static String terminal(ResourceProvider resources, int number) throws IOException {
        return "#version 150\n" + plate(path -> resources.open(
                new ResourceLocation(GTDishanhaiMod.MOD_ID, path)), number - 1);
    }

    static String plate(StarHarvesterPass.Source source, int index) throws IOException {
        String view = VIEWS.get(index);
        String plate = source.read(ROOT + "firmament.frag");
        if (!plate.contains("// {{scenes}}") || !plate.contains("void main()")) {
            throw new IOException("Missing Asteria plate entry point");
        }
        // As in sky.js, copper is in the plate itself and parallax is in deep.glsl.
        String parts = "#define MODE " + (index + 1) + "\n#define VIEW " + view + "\n";
        if (index >= 4) parts += source.read(ROOT + "deep.glsl") + "\n";
        if (index != 0 && index != 4) parts += source.read(ROOT + view + ".glsl") + "\n";
        return plate
                .replace("#version 300 es", "")
                .replace("precision highp float;", "")
                .replace("precision highp int;", "")
                .replace("// {{scenes}}", parts);
    }

    static String code(StarHarvesterPass.Source source, int index) throws IOException {
        return "#define WORLD_SKY\n" + plate(source, index)
                .replace("TAU", "ASTERIA_TAU")
                .replace("out vec4 outColor;", "vec4 outColor;")
                .replace("void main()", "void asteriaPlate(vec2 platePixel)")
                .replace("gl_FragCoord", "platePixel") + """

                uniform int uDetail;
                uniform float uDensity;
                vec3 worldSky(vec2 st) {
                    vec3 dark = vec3(.016, .027, .055);
                    if (uDetail == 0) return dark;
                    // The terminal leaves its subjects on the left, under the loading task panel.
                    float wide = smoothstep(1.05, 1.45, resolution.x / resolution.y);
                    vec2 paper = vec2(1. - st.x, st.y);
                #if MODE == 2 || MODE == 4 || MODE == 8
                    paper += vec2(.16, -.065) * wide;
                #elif MODE == 1
                    paper.y -= .055 * wide;
                #endif
                    asteriaPlate(paper * resolution);
                    vec3 sky = max(outColor.rgb, vec3(0.));
                    return mix(dark, sky, min(uDensity / .70, 1.)) + sky * (.40 * max(0., uDensity - .70));
                }
                """;
    }
}
