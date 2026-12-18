// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.client.jei.series.SeriesRegistry;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock;
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Uses the item taxonomy already shared by the engineering catalog and JEI. */
public final class SeriesTooltipCatalog {
    static final String TEXT = "gt_shanhai.tooltip.series.";
    public static final String CHAOS = "gtsh:chaos_computation";
    public static final String GUIXU = "gtsh:guixu";
    public static final String STELLAR = "gtsh:star_harvester";
    public static final String AETHER = "gtsh:aetherphase";
    private static final Map<ResourceLocation, Optional<Device>> DEVICES = new HashMap<>();
    private static final Map<SeriesRegistry.Definition, Style> STYLES = new HashMap<>();
    private static Map<String, String> englishNames = Map.of();

    public enum Level { T0, T1, T2, T3 }

    public record Style(SeriesRegistry.Definition series, String path, String backgroundArt, int accent, int light, int backdrop) {
        public BrandRegistry.Brand mark() {
            return switch (series.getId()) {
                case STELLAR -> BrandRegistry.STELLAR;
                case GUIXU, CHAOS -> BrandRegistry.IMAGINATION;
                default -> BrandRegistry.GROUP;
            };
        }

        public Component department() {
            return Component.translatable(TEXT + "department", BrandRegistry.GROUP.label(),
                    mark() == BrandRegistry.GROUP ? series.getShortTitle() : mark().label());
        }
    }

    public record Device(Style style, ResourceLocation id, String category, String art, Level level,
                         List<SeriesRegistry.Membership> memberships) {
        Component classification() {
            if (id.getPath().equals("chaos_controller")) return Component.translatable(TEXT + "chaos.rank");
            var archive = EngineeringCatalog.archive(id);
            return archive != null && archive.getProject().equals("guixu")
                    ? Component.translatable("gt_shanhai.guixu.archive.class." + archive.getClassification())
                    : Component.translatable(SeriesRegistry.TEXT + "category." + category);
        }

        Component identity() {
            var product = EngineeringCatalog.product(id);
            if (product != null) return Component.translatable(TEXT + "revision", product.getModel(), product.getRevisionCode());
            var archive = EngineeringCatalog.archive(id);
            return archive == null ? null : Component.literal(archive.getId());
        }

        Component english(Item item) {
            String key = item instanceof BlockItem block ? block.getBlock().getDescriptionId() : item.getDescriptionId();
            String english = englishNames.get(key);
            return english == null || english.equals(Language.getInstance().getOrDefault(key))
                    ? null : Component.literal(english);
        }
    }

    private SeriesTooltipCatalog() {}

    static void reloadEnglish(ResourceManager manager) {
        var names = new HashMap<String, String>();
        for (var resource : manager.getResourceStack(new ResourceLocation(GTDishanhaiMod.MOD_ID, "lang/en_us.json"))) {
            try (var input = resource.open()) {
                Language.loadFromJson(input, (key, value) -> {
                    if (key.startsWith("block.gt_shanhai.") || key.startsWith("item.gt_shanhai.")
                            || key.startsWith("gt_shanhai.machine.")) names.put(key, value);
                });
            } catch (IOException error) {
                GTDishanhaiMod.LOGGER.warn("Could not load English engineering equipment names from {}", resource.sourcePackId(), error);
            }
        }
        englishNames = Map.copyOf(names);
    }

    public static Style style(SeriesRegistry.Definition series) {
        return STYLES.computeIfAbsent(series, definition -> {
            var palette = SeriesRegistry.INSTANCE.theme(definition);
            String path = definition.getId().substring(definition.getId().indexOf(':') + 1);
            return new Style(definition, path, path + "/background",
                    0xff000000 | palette.getAccent(), 0xff000000 | palette.getLight(), palette.getBackground());
        });
    }

    public static Style style(String id) {
        return style(SeriesRegistry.INSTANCE.find(id));
    }

    public static Device device(ItemStack stack) {
        return stack.isEmpty() ? null : device(stack.getItem());
    }

    public static Device device(Item item) {
        var id = ForgeRegistries.ITEMS.getKey(item);
        if (id == null || !id.getNamespace().equals("gt_shanhai")) return null;
        var chaos = item instanceof BlockItem blockItem ? ChaosDeviceBlock.deviceOf(blockItem.getBlock()) : null;
        return DEVICES.computeIfAbsent(id, key -> Optional.ofNullable(classify(key, chaos))).orElse(null);
    }

    private static Device classify(ResourceLocation id, ChaosDeviceBlock.Device chaos) {
        var memberships = SeriesRegistry.INSTANCE.memberships(id);
        if (memberships.isEmpty()) return null;
        var entry = memberships.getFirst();
        // A JEI folder does not opt its members into generic item dossiers or Jade providers.
        switch (entry.getSeries().getId()) {
            case STELLAR, GUIXU, AETHER -> {}
            case CHAOS -> { if (chaos == null) return null; }
            default -> { return null; }
        }
        Style style = style(entry.getSeries());
        Level level = chaos == null ? switch (entry.getCategory()) {
            case "controller" -> Level.T3;
            case "structure" -> Level.T0;
            case "black_hole", "white_hole", "phase", "extraction", "field" -> Level.T2;
            default -> Level.T1;
        } : chaosLevel(chaos);
        String art = chaos == null ? seriesArt(style, id, entry.getCategory()) : style.path() + "/" + chaos.id();
        return new Device(style, id, entry.getCategory(), art, level, memberships);
    }

    public static String chaosArt(ChaosDeviceBlock.Device device) {
        return "chaos_computation/" + device.id();
    }

    public static Level chaosLevel(ChaosDeviceBlock.Device device) {
        return switch (device) {
            case CONTROLLER -> Level.T3;
            case MATRIX, LOGIC, PARALLEL, SYNC, CONVERTER, EXCHANGE, SHELL_FRAME, NODE_HULL, CONFINEMENT,
                    STABILIZER, EXTRACTOR, CAPTURE, DECOMPOSER -> Level.T2;
            default -> Level.T1;
        };
    }

    private static String seriesArt(Style style, ResourceLocation id, String category) {
        if (style.series().getId().equals(AETHER)) return switch (category) {
            case "phase" -> "aetherphase/fold";
            case "structure" -> "aetherphase/structure";
            case "transfer" -> "aetherphase/transfer";
            default -> style.path() + "/series";
        };
        if (style.series().getId().equals(STELLAR) && id.getPath().equals("star_lifter_extractor")) {
            return "star_harvester/capture";
        }
        if (!style.series().getId().equals(GUIXU)) return style.path() + "/series";
        if (id.getPath().equals("guixu_kerr_singularity_engine")) return "guixu/kerr";
        return switch (category) {
            case "black_hole" -> "guixu/black";
            case "white_hole" -> "guixu/white";
            default -> "guixu/series";
        };
    }
}
