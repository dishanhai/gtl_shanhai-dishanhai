package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

/** Read the downstream builders themselves. An upstream bill change must invalidate the corresponding preset. */
class HelioliftGtlDemandTest {
    private static final String CONTROLLERS = "NewMultiBlockMachineController";

    private static Map<String, Long> demand(String type, String id) throws IOException {
        String current = System.getProperty("gtsh.gtl40Mods");
        Path path = current == null ? Path.of("libs/gtladditions-3.6.9Custom-fix1.jar")
                : Path.of(current, System.getProperty("gtsh.gtl40Add"));
        var node = new ClassNode();
        try (var jar = new ZipFile(path.toFile());
             var stream = jar.getInputStream(jar.getEntry("com/gtladd/gtladditions/data/recipes/" + type + ".class"))) {
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        for (var method : node.methods) {
            boolean found = false;
            var quantities = new HashMap<String, Long>();
            for (var instruction : method.instructions) {
                if (!found) {
                    found = instruction instanceof LdcInsnNode key && key.cst.equals(id);
                    continue;
                }
                if (!(instruction instanceof MethodInsnNode call) || !call.owner.endsWith("/GTRecipeBuilder")) continue;
                if (call.name.equals("save")) {
                    assertEquals(4, quantities.size(), id);
                    return quantities;
                }
                if (!call.name.equals("inputFluids")) continue;
                var fluid = assertInstanceOf(MethodInsnNode.class, instruction.getPrevious(), id);
                assertEquals("getFluid", fluid.name, id);
                var amount = assertInstanceOf(LdcInsnNode.class, fluid.getPrevious(), id);
                var producer = amount.getPrevious();
                String state = "";
                if (producer instanceof FieldInsnNode phase && phase.owner.endsWith("/FluidStorageKeys")) {
                    state = "." + phase.name;
                    producer = producer.getPrevious();
                }
                String material = producer instanceof FieldInsnNode field ? field.name :
                        assertInstanceOf(MethodInsnNode.class, producer).name;
                assertNull(quantities.put(material + state, assertInstanceOf(Long.class, amount.cst)), id);
            }
        }
        throw new AssertionError("Missing downstream recipe " + id);
    }

    private static Map<String, Long> run(Tier tier, String name, int ticks) {
        var f = new HelioliftIndustrialFixture(tier);
        f.start(HelioliftProgram.presets(tier, f.s.account.getUnlocked()).stream()
                .filter(p -> p.name().equals(name)).findFirst().orElseThrow());
        for (int i = 0; i < ticks; i++) f.tick(f.s.site.all);
        assertEquals(HelioliftAccount.Mode.PAUSED, f.s.mode());
        return f.link.sent;
    }

    @Test void threeHatchesInOneStandardWave() throws IOException {
        var target = demand("PartMachine", "super_parallel_hatch");
        var output = run(Tier.STANDARD, "超并行仓", 240);
        target.replaceAll((id, n) -> n * 3);
        assertEquals(Map.of("SpaceTime", output.get("gtceu:spacetime"),
                "TranscendentMetal", output.get("gtceu:transcendentmetal"),
                "BlackDwarfMatter", output.get("gtceu:black_dwarf_mtter"),
                "WhiteDwarfMatter", output.get("gtceu:white_dwarf_mtter")), target);
    }

    @Test void recursiveReverseArrayStillNeedsMiracleFromAnotherLine() throws IOException {
        var output = run(Tier.AB, "递归逆转", 240);
        assertEquals(Map.of("Miracle", 100_000_000L, "CosmicElement", output.get("gtceu:cosmic_element"),
                "RawStarMatter.PLASMA", output.get("gtceu:raw_star_matter_plasma"),
                "getPROTO_HALKONITE", output.get("gtladditions:proto_halkonite")),
                demand(CONTROLLERS, "recursive_reverse_array"));
    }

    @Test void crystallizerMatchesOneOWave() throws IOException {
        var output = run(Tier.O, "日相地脉", 240);
        assertEquals(Map.of("MagnetohydrodynamicallyConstrainedStarMatter",
                        output.get("gtceu:magnetohydrodynamicallyconstrainedstarmatter"),
                "Chaos", output.get("gtceu:chaos"), "getPHONON_MEDIUM", output.get("gtladditions:phonon_medium"),
                "TranscendentMetal", output.get("gtceu:transcendentmetal")),
                demand(CONTROLLERS, "heliophase_leyline_crystallizer"));
    }

    @Test void crystalBaseExcludesExternalWaterAndSlurry() throws IOException {
        var output = run(Tier.O, "星门基座", 12_720);
        assertEquals(Map.of("GradePurifiedWater16", 14_400_000_000_000L, "getSTAR_GATE_CRYSTAL_SLURRY", 128_000_000_000L,
                "CosmicSuperconductor", output.get("gtceu:cosmic_superconductor"),
                "TranscendentMetal", output.get("gtceu:transcendentmetal")), demand("StarGate", "crystal_base"));
    }
}
