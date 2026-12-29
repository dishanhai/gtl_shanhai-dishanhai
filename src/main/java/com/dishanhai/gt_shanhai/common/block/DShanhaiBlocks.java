package com.dishanhai.gt_shanhai.common.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.BlockItem;
import net.minecraft.client.renderer.RenderType;

import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.entry.BlockEntityEntry;

import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaBlocks;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftBlocks;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMiniatureBlock;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumMiniatureBlock;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumMiniatureBlockEntity;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumShellBlock;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearMiniatureBlock;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearMiniatureItem;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInnerLatchBlock;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMiniatureBlock;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMiniatureBlockEntity;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterShellBlock;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTierBlock;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

public class DShanhaiBlocks {

    public static final BlockEntry<Block> CASING_ASSEMBLY = GTDishanhaiRegistration.REGISTRATE
        .block("casing_assembly", Block::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .addLayer(() -> RenderType::cutoutMipped)
        .item(BlockItem::new)
        .build()
        .register();

    public static final BlockEntry<Block> CASING_MOLECULAR = GTDishanhaiRegistration.REGISTRATE
        .block("casing_molecular", Block::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .addLayer(() -> RenderType::cutoutMipped)
        .item(BlockItem::new)
        .build()
        .register();

    public static final BlockEntry<Block> CASING_TRANSCENDENT = GTDishanhaiRegistration.REGISTRATE
        .block("casing_transcendent", Block::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .addLayer(() -> RenderType::cutoutMipped)
        .item(BlockItem::new)
        .build()
        .register();

    public static final BlockEntry<Block> CASING_RHENIUM = GTDishanhaiRegistration.REGISTRATE
        .block("casing_rhenium", Block::new)
        .initialProperties(() -> Blocks.IRON_BLOCK)
        .addLayer(() -> RenderType::cutoutMipped)
        .item(BlockItem::new)
        .build()
        .register();

    public static final BlockEntry<Block> CASING_QUANTUM_GLASS = GTDishanhaiRegistration.REGISTRATE
        .block("casing_quantum_glass", Block::new)
        .initialProperties(() -> Blocks.GLASS)
        .addLayer(() -> RenderType::translucent)
        .item(BlockItem::new)
        .build()
        .register();

    public static final BlockEntry<Block> AETHEROPHASIC_CASING = registerCasing("aetherophasic_casing", 0);
    public static final BlockEntry<Block> AETHEROPHASIC_CONDUIT = registerCasing("aetherophasic_conduit", 0);
    public static final BlockEntry<Block> AETHEROPHASIC_FASTENER = registerCasing("aetherophasic_fastener", 0);
    public static final BlockEntry<Block> AETHEROPHASIC_APERTURE = registerCasing("aetherophasic_aperture", 10);
    public static final BlockEntry<Block> AETHEROPHASIC_STELLAR_SURFACE = registerCasing("aetherophasic_stellar_surface", 15);
    public static final BlockEntry<Block> AETHEROPHASIC_STRUCTURAL_RIB = registerCasing("aetherophasic_structural_rib", 0);
    public static final BlockEntry<Block> AETHEROPHASIC_HEAT_VENT = registerCasing("aetherophasic_heat_vent", 0);
    public static final BlockEntry<Block> AETHEROPHASIC_OPTICAL_COUPLER = registerCasing("aetherophasic_optical_coupler", 0);

    static {
        registerCasing("stellar_foundry_armor", 0);
        registerCasing("stellar_foundry_emitter", 5);
        registerCasing("stellar_foundry_grating", 0);
        registerCasing("stellar_foundry_exchanger", 0);
        registerCasing("stellar_foundry_die", 0);
        registerCasing("stellar_foundry_bed", 0);
        registerCasing("stellar_foundry_collector", 9);
    }

    public static final BlockEntry<Block> STARFALL_SPEAR_CASING = starfallShell("casing", 0);
    public static final BlockEntry<Block> STARFALL_SPEAR_RING = starfallShell("ring", 5);
    public static final BlockEntry<Block> STARFALL_SPEAR_EMITTER = starfallShell("emitter", 12);
    public static final BlockEntry<Block> STARFALL_SPEAR_OBELISK = starfallShell("obelisk", 8);
    public static final Map<StarLifterGeometry.Surface, BlockEntry<StarLifterShellBlock>> STAR_LIFTER_SHELL = registerStarLifterShell();
    public static final BlockEntry<StellarTierBlock> STAR_LIFTER_TERMINAL = registerStellarTierBlock("star_lifter_terminal");
    public static final BlockEntry<StellarTierBlock> STAR_LIFTER_INTERFACE = registerStellarTierBlock("star_lifter_interface");
    public static final BlockEntry<StellarTierBlock> STAR_LIFTER_MANIFOLD = registerStellarTierBlock("star_lifter_manifold");
    public static final BlockEntry<StarLifterInnerLatchBlock> STAR_LIFTER_INNER_LATCH = GTDishanhaiRegistration.REGISTRATE
            .block("star_lifter_inner_latch", StarLifterInnerLatchBlock::new)
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .item(BlockItem::new)
            .build()
            .register();
    public static final Map<Character, BlockEntry<MillenniumShellBlock>> MILLENNIUM_SHELL = Map.of(
            'B', millenniumShell("millennium_armor", false),
            'C', millenniumShell("millennium_rim", false),
            'D', millenniumShell("millennium_reflector", false),
            'E', millenniumShell("millennium_signal", true),
            'F', millenniumShell("millennium_joint", false),
            'G', millenniumShell("millennium_lattice", true),
            'H', millenniumShell("millennium_core", true),
            'I', millenniumShell("millennium_corona", true));
    public static final BlockEntry<Block> MILLENNIUM_DOCK = GTDishanhaiRegistration.REGISTRATE
            .block("millennium_dock", Block::new)
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .item(BlockItem::new)
            .build()
            .register();
    public static final BlockEntry<MillenniumMiniatureBlock> MILLENNIUM_MINIATURE = GTDishanhaiRegistration.REGISTRATE
            .block("millennium_miniature", MillenniumMiniatureBlock::new)
            .item(BlockItem::new)
            .build()
            .register();
    public static final BlockEntityEntry<MillenniumMiniatureBlockEntity> MILLENNIUM_MINIATURE_ENTITY =
            GTDishanhaiRegistration.REGISTRATE.blockEntity("millennium_miniature", MillenniumMiniatureBlockEntity::new)
                    .validBlock(MILLENNIUM_MINIATURE)
                    .register();
    public static final BlockEntry<StarLifterMiniatureBlock> STAR_LIFTER_MINIATURE = GTDishanhaiRegistration.REGISTRATE
            .block("star_lifter_miniature", StarLifterMiniatureBlock::new)
            .item(BlockItem::new)
            .build()
            .register();
    public static final BlockEntityEntry<StarLifterMiniatureBlockEntity> STAR_LIFTER_MINIATURE_ENTITY =
            GTDishanhaiRegistration.REGISTRATE.blockEntity("star_lifter_miniature", StarLifterMiniatureBlockEntity::new)
                    .validBlock(STAR_LIFTER_MINIATURE)
                    .register();
    public static final BlockEntry<HelioliftMiniatureBlock> HELIOLIFT_MINIATURE = GTDishanhaiRegistration.REGISTRATE
            .block("heliolift_miniature", HelioliftMiniatureBlock::new)
            .item(BlockItem::new)
            .build()
            .register();
    public static final BlockEntityEntry<StellarMiniatureBlockEntity> HELIOLIFT_MINIATURE_ENTITY =
            GTDishanhaiRegistration.REGISTRATE.<StellarMiniatureBlockEntity>blockEntity(
                            "heliolift_miniature", StellarMiniatureBlockEntity::new)
                    .validBlock(HELIOLIFT_MINIATURE)
                    .register();
    public static final BlockEntry<StarfallSpearMiniatureBlock> STARFALL_SPEAR_MINIATURE = GTDishanhaiRegistration.REGISTRATE
            .block("starfall_spear_miniature", StarfallSpearMiniatureBlock::new)
            .item(StarfallSpearMiniatureItem::new)
            .build()
            .register();
    public static final BlockEntityEntry<StellarMiniatureBlockEntity> STARFALL_SPEAR_MINIATURE_ENTITY =
            GTDishanhaiRegistration.REGISTRATE.<StellarMiniatureBlockEntity>blockEntity("starfall_spear_miniature",
                            (type, pos, state) -> new StellarMiniatureBlockEntity(type, pos, state, 1.0 / 16))
                    .validBlock(STARFALL_SPEAR_MINIATURE)
                    .register();

    private static BlockEntry<MillenniumShellBlock> millenniumShell(String name, boolean emissive) {
        return GTDishanhaiRegistration.REGISTRATE.block(name, MillenniumShellBlock::new)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                // A moving lamp must not leave block light behind at its construction coordinates.
                .properties(properties -> properties.emissiveRendering((state, level, pos) -> emissive))
                .item(BlockItem::new)
                .build()
                .register();
    }

    private static Map<StarLifterGeometry.Surface, BlockEntry<StarLifterShellBlock>> registerStarLifterShell() {
        var blocks = new EnumMap<StarLifterGeometry.Surface, BlockEntry<StarLifterShellBlock>>(StarLifterGeometry.Surface.class);
        for (var surface : StarLifterGeometry.Surface.values()) {
            var block = GTDishanhaiRegistration.REGISTRATE
                    .block("star_lifter_" + surface.name().toLowerCase(Locale.ROOT), StarLifterShellBlock::new)
                    .initialProperties(() -> Blocks.IRON_BLOCK)
                    .item(BlockItem::new)
                    .build()
                    .register();
            blocks.put(surface, block);
        }
        return Map.copyOf(blocks);
    }

    private static BlockEntry<StellarTierBlock> registerStellarTierBlock(String name) {
        return GTDishanhaiRegistration.REGISTRATE.block(name, StellarTierBlock::new)
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .item(BlockItem::new)
            .build()
            .register();
    }

    private static BlockEntry<Block> starfallShell(String part, int lightLevel) {
        // 成型后由实体模型显示，施工方块仍可选取，不能剔除旁边主控的面。
        return GTDishanhaiRegistration.REGISTRATE.block("starfall_spear_" + part, Block::new)
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(properties -> properties.noOcclusion().lightLevel(state -> lightLevel))
            .item(BlockItem::new)
            .build()
            .register();
    }

    private static BlockEntry<Block> registerCasing(String name, int lightLevel) {
        return GTDishanhaiRegistration.REGISTRATE.block(name, Block::new)
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(properties -> properties.lightLevel(state -> lightLevel))
            .item(BlockItem::new)
            .build()
            .register();
    }

    /** 由 {@code GTDishanhaiGTAddon.initializeAddon()} 呼叫，藉此在 RegisterEvent 之前完成上面的靜態註冊。 */
    public static void init() {
        AsteriaBlocks.init();
        HelioliftBlocks.init();
    }

    private DShanhaiBlocks() {}
}
