package com.dishanhai.gt_shanhai.common.machine.part;

import com.gregtechceu.gtceu.api.GTValues;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Static item specifications and mount points. An item never reports the state of a placed machine. */
public record HatchGuide(Kind kind, int tier) {
    public static final String TEXT = "gt_shanhai.hatch.";
    private static final String THREAD = "gt_shanhai.recipe_threads.hatch.tooltip.";
    private static final String STOCK = "gt_shanhai.machine.me_stellar_stock_part_machine.tooltip.";
    private static final String CORE = "gt_shanhai.cloud.ae_core.tooltip.";
    private static final String MINER = "gt_shanhai.millennium_miner_hatch.";

    public enum Kind {
        TAG("big_tag_filter_stock_bus", "item"),
        BUS("me_requestable_input_bus", "item"),
        FLUID("me_requestable_input_hatch", "fluid"),
        DUAL("input_dual_hatch", "input"),
        STOCK("me_stellar_stock_part_machine", "input"),
        THREAD("recipe_thread_hatch", "thread"),
        HUB("maintenance_hatch", "hub"),
        CLEAN("cosmic_clean_gravity_maintenance_hatch", "clean"),
        PROGRAM("programmable_hatch", "item"),
        OVERCLOCK("overclock_hatch", "input"),
        DISK("me_disk_hatch", "disk"),
        SYNTHESIS("self_synthesis_chamber", "standalone"),
        PATTERN("recipe_type_pattern_buffer", "io"),
        PROXY("recipe_type_pattern_buffer_proxy", "io"),
        PHASE("reliable_me_async_output_buffer", "output"),
        RAIL("me_starrail_output_matrix", "output"),
        COMPUTE("logical_compute_hatch", "compute"),
        DIVERGENCE("divergence_engine", "divergence"),
        PARALLEL("super_parallel_core", "matrix"),
        CLOUD("cloud_pattern_library_ae_core", "library"),
        MINER("millennium_miner_hatch", "miner");

        private final String path, slot, key;

        Kind(String path, String slot) {
            this.path = path;
            this.slot = slot;
            this.key = name().toLowerCase(Locale.ROOT);
        }
    }

    // An explicit allowlist prevents native GT parts, reserved sockets and existing dossiers from being rethemed.
    private static final Map<String, HatchGuide> PARTS = index();

    private static Map<String, HatchGuide> index() {
        var parts = new HashMap<String, HatchGuide>();
        for (Kind k : Kind.values()) {
            if (k == Kind.PROGRAM || k == Kind.OVERCLOCK) {
                for (int tier = k == Kind.PROGRAM ? GTValues.ULV : GTValues.LV; tier <= GTValues.MAX; tier++) {
                    String prefix = tier == GTValues.MAX ? "" : GTValues.VN[tier].toLowerCase(Locale.ROOT) + "_";
                    parts.put(prefix + k.path, new HatchGuide(k, tier));
                }
            } else parts.put(k.path, new HatchGuide(k, -1));
        }
        return Map.copyOf(parts);
    }

    public static @Nullable HatchGuide find(@Nullable ResourceLocation id) {
        return id != null && id.getNamespace().equals("gt_shanhai") ? PARTS.get(id.getPath()) : null;
    }

    public static MutableComponent text(String key, Object... args) {
        return Component.translatable(TEXT + key, args);
    }

    public Component purpose() {
        return kind == Kind.THREAD ? Component.translatable(THREAD + "0") : text("purpose." + kind.key);
    }
    public Component socket() { return text("slot." + kind.slot); }

    /** Ratings for comparison. Configurable capacities are explicitly defaults, never a local config read. */
    public Component specification() {
        return switch (kind) {
            case PROGRAM -> {
                int n = Math.max(1, tier);
                yield text("spec.dual", n * n, n);
            }
            case DUAL -> text("spec.dual", 4, 2);
            case OVERCLOCK -> {
                long max = DShanhaiOverclockHatchMachine.getMaxDivisorForTier(tier);
                yield max == 2 ? text("spec.fixed", max) : text("spec.overclock", max);
            }
            case DISK -> text("spec.disk", MEDiskHatchPartMachine.DEFAULT_DISK_SLOT_COUNT);
            case SYNTHESIS -> text("spec.synthesis", SelfSynthesisChamberPartMachine.PATTERN_SLOTS);
            case PATTERN -> text("spec.pattern", RecipeTypePatternBufferPartMachine.DEFAULT_PATTERN_COUNT,
                    RecipeTypePatternBufferPartMachine.DEFAULT_WILDCARD_SLOT_COUNT);
            case PARALLEL -> text("spec.parallel", String.format(Locale.ROOT, "%,d", Integer.MAX_VALUE));
            case DIVERGENCE -> text("spec.divergence", DShanhaiDivergenceEngineMachine.PARALLEL_PER_ITEM,
                    DShanhaiDivergenceEngineMachine.THREADS_PER_SEED);
            default -> text("spec." + kind.key);
        };
    }

    public List<Component> operation() {
        return switch (kind) {
            case THREAD -> legacy(THREAD, "1", "2", "4", "5", "6");
            case STOCK -> legacy(STOCK, "0", "2", "3");
            case CLOUD -> legacy(CORE, "network", "owner");
            case MINER -> legacy(MINER, "use", "control");
            case BUS, FLUID -> List.of(text("use.request"));
            case DUAL -> List.of(text("use.request"), text("use.dual"));
            case PATTERN -> List.of(text("use.pattern"), text("use.circuit"), text("use.wildcard"),
                    text("use.stock_input"), text("use.stock_filter"), text("use.products"));
            case RAIL -> List.of(text("use.rail"), text("use.priority"), text("use.rail_readings"));
            case OVERCLOCK -> List.of(text(DShanhaiOverclockHatchMachine.getMaxDivisorForTier(tier) == 2
                    ? "use.fixed" : "use.overclock"), text("use.round"));
            case HUB -> List.of(text("use.hub"), text("use.hub_limits"));
            default -> List.of(text("use." + kind.key));
        };
    }

    public List<Component> connection() {
        return switch (kind) {
            case THREAD -> legacy(THREAD, "3");
            case STOCK -> legacy(STOCK, "1");
            case CLOUD -> legacy(CORE, "role");
            case MINER -> legacy(MINER, "power");
            case BUS, FLUID, DUAL -> List.of(text("fit.request"), text("fit.favorite"));
            case PATTERN -> List.of(text("fit.pattern"), text("fit.remote"), text("fit.power"),
                    text("fit.layout"), text("fit.resize"));
            case PHASE, RAIL -> List.of(text("fit.output"));
            default -> List.of(text("fit." + kind.key));
        };
    }

    private static List<Component> legacy(String prefix, String... names) {
        return java.util.Arrays.stream(names).<Component>map(name -> Component.translatable(prefix + name)).toList();
    }

    public @Nullable Component inscription() {
        return switch (kind) {
            case HUB, DIVERGENCE, COMPUTE -> text("inscription." + kind.key);
            default -> null;
        };
    }

    /** These are also the guide lines supplied to GT's machine information panel, search and narration. */
    public List<Component> nativeLines() {
        var lines = new ArrayList<Component>();
        lines.add(purpose());
        lines.add(specification());
        lines.add(socket());
        lines.addAll(operation());
        lines.addAll(connection());
        var mark = inscription();
        if (mark != null) lines.add(mark);
        return lines;
    }

    public static void append(ItemStack stack, List<Component> lines) {
        var guide = find(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        if (guide != null) lines.addAll(guide.nativeLines());
    }
}
