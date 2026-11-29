package com.dishanhai.gt_shanhai.common.machine.aetherophasic;

import com.dishanhai.gt_shanhai.api.structure.GTStructure;
import com.dishanhai.gt_shanhai.api.structure.GTStructureBinary;
import com.dishanhai.gt_shanhai.api.structure.GTStructureResources;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.Reader;
import java.util.List;
import java.util.stream.StreamSupport;

/** 山海：以太相引擎 JSON 数据；调色板 A 起编号，切片保持 NBT 的 [z][y][x] 原序。 */
final class AetherophasicEngineLayout {
    static final String RESOURCE = "/assets/gt_shanhai/multiblock/aetherophasic_engine.json";

    final List<JsonObject> palette;
    final String[][] aisles;
    final char controllerSymbol;
    final char hatchSymbol;

    private AetherophasicEngineLayout(GTStructure structure) {
        var root = structure.metadata();
        if (root.get("format_version").getAsInt() != 1) {
            throw new IllegalArgumentException("Unsupported aetherophasic structure format");
        }
        var size = root.getAsJsonArray("size");
        if (size.size() != 3) throw new IllegalArgumentException("Expected X/Y/Z size");
        int width = size.get(0).getAsInt();
        int height = size.get(1).getAsInt();
        int depth = size.get(2).getAsInt();
        if (width <= 0 || height <= 0 || depth <= 0) {
            throw new IllegalArgumentException("Invalid aetherophasic structure size");
        }
        palette = StreamSupport.stream(root.getAsJsonArray("palette").spliterator(), false)
                .map(entry -> entry.getAsJsonObject()).toList();
        if (palette.isEmpty() || palette.size() > 26) {
            throw new IllegalArgumentException("Invalid aetherophasic palette size");
        }
        controllerSymbol = root.get("controller_symbol").getAsCharacter();
        hatchSymbol = root.get("hatch_symbol").getAsCharacter();
        if (controllerSymbol == hatchSymbol || controllerSymbol < 'A' || hatchSymbol < 'A'
                || controllerSymbol >= 'A' + palette.size() || hatchSymbol >= 'A' + palette.size()) {
            throw new IllegalArgumentException("Invalid aetherophasic marker symbols");
        }
        aisles = structure.aisles();
        int controllers = 0;
        int hatches = 0;
        var controller = root.getAsJsonArray("controller");
        if (controller.size() != 3) throw new IllegalArgumentException("Expected controller X/Y/Z");
        for (int z = 0; z < depth; z++) {
            for (int y = 0; y < height; y++) {
                String row = aisles[z][y];
                for (int x = 0; x < width; x++) {
                    char symbol = row.charAt(x);
                    if (symbol != ' ' && (symbol < 'A' || symbol >= 'A' + palette.size())) {
                        throw new IllegalArgumentException("Unknown aetherophasic symbol: " + symbol);
                    }
                    if (symbol == hatchSymbol) hatches++;
                    if (symbol == controllerSymbol) {
                        controllers++;
                        if (x != controller.get(0).getAsInt() || y != controller.get(1).getAsInt()
                                || z != controller.get(2).getAsInt()) {
                            throw new IllegalArgumentException("Controller position differs from structure");
                        }
                    }
                }
            }
        }
        if (controllers != 1 || hatches != 6) {
            throw new IllegalArgumentException("Expected one controller and six hatch positions");
        }
    }

    static AetherophasicEngineLayout read(Reader reader) {
        try {
            return new AetherophasicEngineLayout(GTStructureBinary.parse(reader));
        } catch (IOException error) {
            throw new IllegalArgumentException(error.getMessage(), error);
        }
    }

    static AetherophasicEngineLayout load() {
        return new AetherophasicEngineLayout(
                GTStructureResources.load(new ResourceLocation("gt_shanhai", "aetherophasic_engine")));
    }
}
