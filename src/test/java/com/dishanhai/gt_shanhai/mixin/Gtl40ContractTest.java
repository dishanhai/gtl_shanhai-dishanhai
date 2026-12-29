package com.dishanhai.gt_shanhai.mixin;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

import java.net.JarURLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static com.dishanhai.gt_shanhai.mixin.RecipeThreadTimingMixinCompatibilityTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** Only testGtl40 and testGtl40Star run this suite. Neither old compile JARs nor missing modern targets may pass it. */
class Gtl40ContractTest {
    private static final String MATCH = "org/gtlcore/gtlcore/api/recipe/RecipeRunner$InputMatch";
    private static final String ADD = "com/gtladd/gtladditions/";
    private static final String LOGIC = ADD + "api/machine/logic/";
    private static final String CONTROLLER = ADD + "common/machine/multiblock/controller/";
    private static final String HOLDER = "Lcom/gregtechceu/gtceu/api/machine/feature/IRecipeLogicMachine;";
    private static final String RECIPE = "Lcom/gregtechceu/gtceu/api/recipe/GTRecipe;";

    @BeforeAll static void originals() throws Exception {
        verify(System.getProperty("gtsh.gtl40Core"), MATCH);
        verify(System.getProperty("gtsh.gtl40Engine"), "org/cgse/core/GraphCompiler");
        verify(System.getProperty("gtsh.gtl40Add"), LOGIC + "MutableRecipesLogic");
    }

    private static void verify(String name, String type) throws Exception {
        var path = Path.of(System.getProperty("gtsh.gtl40Mods"), name);
        var resources = Gtl40ContractTest.class.getClassLoader().resources(type + ".class").toList();
        assertEquals(1, resources.size(), resources.toString());
        var connection = (JarURLConnection) resources.getFirst().openConnection();
        assertTrue(Files.isSameFile(path, Path.of(connection.getJarFileURL().toURI())), resources.toString());
    }

    @Test void virtualHooksOnlyObserveTheRealConsumeCall() throws Exception {
        var match = read(MATCH);
        var mixin = registered("gtlcore", "GtlCoreVirtualInputMatchMixin");
        assertEquals(List.of(MATCH.replace('/', '.')), value(target(mixin), "targets"));
        for (var type : List.of(match, mixin)) {
            assertTrue(type.fields.stream().anyMatch(f -> f.name.equals("holder") && f.desc.equals(HOLDER)));
        }
        var run = method(match, "run", "(" + RECIPE + "Z)Z");
        for (String name : List.of("check", "consume")) {
            var caller = method(match, name, "(" + RECIPE + ")Z");
            var calls = Arrays.stream(caller.instructions.toArray())
                    .filter(i -> i instanceof MethodInsnNode k && k.owner.equals(MATCH) && k.name.equals("run"))
                    .map(MethodInsnNode.class::cast).toList();
            assertEquals(1, calls.size());
            assertEquals(run.desc, calls.getFirst().desc);
            assertEquals(name.equals("check") ? Opcodes.ICONST_1 : Opcodes.ICONST_0,
                    calls.getFirst().getPrevious().getOpcode());
        }
        for (String kind : List.of("Inject", "ModifyExpressionValue")) {
            var hook = injection(mixin, kind, "consume", "INVOKE");
            assertEquals(1, value(hook, "require"));
            assertEquals("L" + MATCH + ";run" + run.desc, value(at(hook), "target"));
        }
    }

    @Test void matrixInheritsTheBaseLimiter() throws Exception {
        var matrix = CONTROLLER + "ApocalypticTorsionQuantumMatrix$Companion$ApocalypticTorsionQuantumMatrixLogic";
        parallel("GTLAddMultipleRecipesLogic", "RecipeThreadGTLAddLogicMixin", "RecipeThreadSpecialParallelMixin",
                "getMaxParallel", "(" + RECIPE + "J)J", matrix, List.of());
    }

    @Test void pcbInheritsButBothMutableOverridesStillNeedReturnHooks() throws Exception {
        var pcb = CONTROLLER + "mutable/MutablePCBFactoryMachine$createRecipeLogic$1";
        var overrides = List.of(12, 13).stream().map(i -> ADD + "common/modify/MutableMultiBlockModify$setOtherMutable$"
                + i + "$1$createRecipeLogic$1").toList();
        parallel("MutableRecipesLogic", "RecipeThreadMutableLogicMixin", "RecipeThreadSpecialMutableParallelMixin",
                "calculateParallel", "(" + HOLDER + RECIPE + "J)Lit/unimi/dsi/fastutil/longs/LongLongPair;", pcb, overrides);
    }

    private static void parallel(String base, String baseMixin, String specialMixin, String name, String desc,
                                 String inherited, List<String> overrides) throws Exception {
        var parent = read(LOGIC + base);
        method(parent, name, desc);
        // Matrix goes through two wireless logic subclasses. Neither may shadow the base hook.
        for (var child = read(inherited); !child.name.equals(parent.name); child = read(child.superName)) {
            assertTrue(child.name.startsWith(ADD), "Missing limiter in ancestry of " + inherited);
            assertFalse(child.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(desc)), child.name);
        }
        var common = registered("gtladditions", baseMixin);
        assertEquals(List.of(Type.getObjectType(parent.name)), value(target(common), "value"));
        var head = injection(common, "ModifyVariable", name, "HEAD");
        assertEquals(true, value(head, "argsOnly"));
        assertEquals(0, value(head, "ordinal"));
        var special = registered("gtladditions", specialMixin);
        assertEquals(0, value(injection(special, "Inject", name, "RETURN"), "require"));
        var targets = (List<?>) value(target(special), "targets");
        assertTrue(targets.contains(inherited.replace('/', '.')));
        for (var override : overrides) {
            assertTrue(targets.contains(override.replace('/', '.')));
            method(read(override), name, desc);
        }
    }

    private static ClassNode registered(String module, String name) throws Exception {
        var config = Files.readString(Path.of("src/main/resources/gt_shanhai." + module + ".mixin.json"));
        var json = JsonParser.parseString(config).getAsJsonObject();
        assertTrue(json.getAsJsonArray("mixins").asList().stream().anyMatch(e -> name.equals(e.getAsString())), name);
        return read(json.get("package").getAsString().replace('.', '/') + "/" + name);
    }

    private static MethodNode method(ClassNode type, String name, String desc) {
        return type.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc)).findFirst()
                .orElseThrow(() -> new AssertionError(type.name + "." + name + desc));
    }

    private static AnnotationNode target(ClassNode type) {
        return annotations(type.visibleAnnotations, type.invisibleAnnotations).stream()
                .filter(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")).findFirst().orElseThrow();
    }

    private static AnnotationNode at(AnnotationNode hook) {
        Object at = value(hook, "at");
        return (AnnotationNode) (at instanceof List<?> list ? list.getFirst() : at);
    }

    private static AnnotationNode injection(ClassNode mixin, String kind, String name, String where) {
        for (var callback : mixin.methods) {
            for (var hook : annotations(callback.visibleAnnotations, callback.invisibleAnnotations)) {
                if (!hook.desc.endsWith("/" + kind + ";") || !List.of(name).equals(value(hook, "method"))) continue;
                assertEquals(where, value(at(hook), "value"));
                if (!name.equals("consume")) {
                    assertTrue(Arrays.stream(callback.instructions.toArray()).anyMatch(i -> i instanceof MethodInsnNode k
                            && k.owner.endsWith("/NativeRecipeThreadRuntime") && k.name.equals("limitParallel")
                            && k.desc.equals("(J)J")), callback.name);
                }
                return hook;
            }
        }
        throw new AssertionError(mixin.name + " missing @" + kind + " on " + name);
    }
}
