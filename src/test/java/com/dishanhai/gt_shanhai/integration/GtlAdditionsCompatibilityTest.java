package com.dishanhai.gt_shanhai.integration;

// Author: dishanhai
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks actual compiled references and injection sites without initializing Minecraft. */
class GtlAdditionsCompatibilityTest {
    private static final String PREFIX = "com/gtladd/gtladditions/";
    private static final String GTL40 = System.getProperty("gtsh.gtl40Mods");
    private static final String JAR = GTL40 == null ? "libs/gtladditions-3.6.9Custom-fix1.jar"
            : Path.of(GTL40, System.getProperty("gtsh.gtl40Add")).toString();

    private static boolean checkOwner(String owner) {
        return owner.startsWith(PREFIX) || GTL40 != null
                && (owner.startsWith("org/gtlcore/gtlcore/") || owner.startsWith("org/cgse/"));
    }

    @Test
    void inputPrecheckNeverConsumesTheRecipe() throws IOException {
        try (ZipFile jar = new ZipFile(JAR)) {
            if (GTL40 != null) {
                // Core 1.2.3.4 owns the probe now. The ADD hooks only choose patterns / skip repeats.
                assertTrue(jar.getEntry(PREFIX + "mixin/gtlcore/recipe/RecipeRunnerHelperMixin.class") == null);
                for (String name : List.of("gtladditions$prioritizeSuperPatterns", "gtladditions$alreadyTried")) {
                    var hook = method(jar, "mixin/gtlcore/recipe/RecipeRunnerMixin", name);
                    assertTrue(java.util.Arrays.stream(hook.instructions.toArray()).noneMatch(
                            i -> i instanceof MethodInsnNode k && List.of("consume", "handleRecipeInput").contains(k.name)));
                }
                return;
            }
            MethodNode check = method(jar, "mixin/gtlcore/recipe/RecipeRunnerHelperMixin",
                    "gtladditions$matchCompleteRecipeInput");
            var calls = java.util.Arrays.stream(check.instructions.toArray())
                    .filter(i -> i instanceof MethodInsnNode)
                    .map(i -> (MethodInsnNode) i)
                    .filter(i -> i.owner.equals("org/gtlcore/gtlcore/api/recipe/RecipeRunnerHelper"))
                    .map(i -> i.name + i.desc).toList();
            assertEquals(List.of("matchRecipeInputNoMEInnerCache("
                    + "Lcom/gregtechceu/gtceu/api/capability/recipe/IRecipeCapabilityHolder;"
                    + "Lcom/gregtechceu/gtceu/api/recipe/GTRecipe;)Z"), calls);
        }
    }

    @Test
    void quantityAndStartupAreSeparateLongOperations() throws Exception {
        try (ZipFile jar = new ZipFile(JAR)) {
            String owner = "common/machine/multiblock/controller/ArcanicAstrograph";
            String logic = owner + "$Companion$ArcanicAstrographRecipeLogic";
            MethodNode cosmos = method(jar, logic, "findCosmosSimulationRecipe");
            assertEquals(1, calls(cosmos, "getParallel", "(Lcom/gregtechceu/gtceu/api/capability/recipe/IRecipeCapabilityHolder;Lcom/gregtechceu/gtceu/api/recipe/GTRecipe;J)J"));
            assertEquals(1, calls(cosmos, "calculateCosmosStartupEnergy", "(JJZ)Ljava/math/BigInteger;"));
            assertEquals(1, calls(cosmos, "consumeStartup$gtladditions", "(Lcom/gregtechceu/gtceu/api/recipe/GTRecipe;Ljava/math/BigInteger;)Lcom/gregtechceu/gtceu/api/recipe/GTRecipe;"));
            assertEquals(1, calls(method(jar, logic, "findAndHandleRecipe"), "resetCompression", "()V"));
            assertEquals(2, calls(method(jar, logic, "onRecipeFinish"), "resetCompression", "()V"));
            assertEquals(1, calls(method(jar, owner, "setWorkingEnabled"), "resetCompression", "()V"));
        }
    }

    @Test
    void mutableLogicIdentitiesAndClientAmountFormatterStillMatch() throws Exception {
        try (ZipFile jar = new ZipFile(JAR)) {
            String stem = "common/modify/MutableMultiBlockModify$setOtherMutable$";
            String suffix = "$1$createRecipeLogic$1";
            MethodNode assembly = method(jar, stem + "12" + suffix, "calculateParallel");
            MethodNode excitation = method(jar, stem + "13" + suffix, "calculateParallel");
            assertEquals(1, calls(assembly, "getInputEUt", "(Lcom/gregtechceu/gtceu/api/recipe/GTRecipe;)J"));
            assertTrue(java.util.Arrays.stream(excitation.instructions.toArray())
                    .anyMatch(i -> i instanceof FieldInsnNode f && f.name.equals("FUEL_REFINING_RECIPES")));
            MethodNode render = method(jar, "api/gui/GTLytSlotGrid$GTLytSlot", "render");
            assertEquals(0, calls(render, "valueOf", "(J)Ljava/lang/String;"));
            assertEquals(1, calls(render, "formatAmount", "(JLappeng/api/stacks/AmountFormat;)Ljava/lang/String;"));
        }
    }

    private static MethodNode method(ZipFile jar, String type, String method) throws IOException {
        var entry = jar.getEntry(PREFIX + type + ".class");
        assertNotNull(entry, type);
        try (var input = jar.getInputStream(entry)) {
            var node = new ClassNode();
            new ClassReader(input).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            var methods = node.methods.stream().filter(m -> m.name.equals(method)).toList();
            assertEquals(1, methods.size(), type + "." + method);
            return methods.get(0);
        }
    }

    private static long calls(MethodNode method, String name, String descriptor) {
        return java.util.Arrays.stream(method.instructions.toArray())
                .filter(i -> i instanceof MethodInsnNode call && call.name.equals(name) && call.desc.equals(descriptor))
                .count();
    }


    private static Path classRoot(String name) throws Exception {
        var type = Class.forName("com.dishanhai.gt_shanhai." + name, false, GtlAdditionsCompatibilityTest.class.getClassLoader());
        var root = Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
        assertTrue(Files.isDirectory(root), "Expected compiled main classes at " + root);
        return root;
    }

    @Test
    void requiredMixinTargetClassesExistInTheTargetJar() throws Exception {
        Set<String> missing = new TreeSet<>();
        try (ZipFile jar = new ZipFile(JAR);
             var files = Files.walk(classRoot("mixin.GtlCoreVirtualInputMatchMixin").resolve("com/dishanhai/gt_shanhai/mixin"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".class")).toList()) {
                ClassNode node = new ClassNode();
                new ClassReader(Files.readAllBytes(file)).accept(node, ClassReader.SKIP_CODE);
                List<AnnotationNode> annotations = new ArrayList<>();
                if (node.visibleAnnotations != null) annotations.addAll(node.visibleAnnotations);
                if (node.invisibleAnnotations != null) annotations.addAll(node.invisibleAnnotations);
                if (annotations.stream().anyMatch(a -> a.desc.equals("Lorg/spongepowered/asm/mixin/Pseudo;"))) continue;
                for (AnnotationNode annotation : annotations) {
                    if (!annotation.desc.equals("Lorg/spongepowered/asm/mixin/Mixin;")) continue;
                    for (int i = 0; i < annotation.values.size(); i += 2) {
                        if (!List.of("value", "targets").contains(annotation.values.get(i))) continue;
                        for (Object target : (List<?>) annotation.values.get(i + 1)) {
                            String owner = target instanceof Type type ? type.getInternalName()
                                    : target.toString().replace('.', '/');
                            if (!checkOwner(owner)) continue;
                            boolean absent = owner.startsWith(PREFIX) ? jar.getEntry(owner + ".class") == null
                                    : getClass().getClassLoader().getResource(owner + ".class") == null;
                            if (absent) {
                                missing.add(node.name + " -> " + owner);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "Missing required Mixin targets:\n" + String.join("\n", missing));
    }

    @Test
    void compiledCallsAndFieldsLinkAgainstTheTargetJar() throws Exception {
        Set<String> failures = new TreeSet<>();
        try (ZipFile jar = new ZipFile(JAR)) {
            Map<String, ApiClass> classes = new HashMap<>();
            for (Path root : List.of(classRoot("mixin.GtlCoreVirtualInputMatchMixin"), classRoot("KotlinSupport"))) {
                try (var files = Files.walk(root)) {
                    for (Path file : files.filter(p -> p.toString().endsWith(".class")).toList()) {
                        String caller = root.relativize(file).toString();
                        new ClassReader(Files.readAllBytes(file)).accept(new ClassVisitor(Opcodes.ASM9) {
                            @Override
                            public MethodVisitor visitMethod(int access, String name, String descriptor,
                                                             String signature, String[] exceptions) {
                                return new MethodVisitor(Opcodes.ASM9) {
                                    @Override
                                    public void visitMethodInsn(int opcode, String owner, String name,
                                                                String descriptor, boolean isInterface) {
                                        check(owner, name + descriptor, true);
                                    }

                                    @Override
                                    public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                                        check(owner, name + ":" + descriptor, false);
                                    }

                                    private void check(String owner, String member, boolean method) {
                                        if (!checkOwner(owner)) return;
                                        try {
                                            if (!hasMember(jar, classes, owner, member, method, new HashSet<>())) {
                                                failures.add(caller + " -> " + owner + "." + member);
                                            }
                                        } catch (IOException error) {
                                            throw new java.io.UncheckedIOException(error);
                                        }
                                    }
                                };
                            }
                        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    }
                }
            }
        }
        assertTrue(failures.isEmpty(), "Unresolved API references in " + JAR + ":\n" + String.join("\n", failures));
    }

    private static boolean hasMember(ZipFile jar, Map<String, ApiClass> classes, String owner,
                                     String member, boolean method, Set<String> visited) throws IOException {
        if (owner == null || !visited.add(owner)) return false;
        ApiClass api = readClass(jar, classes, owner);
        if (api == null) return false;
        if ((method ? api.methods : api.fields).contains(member)) return true;
        if (member.startsWith("<init>")) return false;
        if (hasMember(jar, classes, api.parent, member, method, visited)) return true;
        for (String contract : api.interfaces) {
            if (hasMember(jar, classes, contract, member, method, visited)) return true;
        }
        return false;
    }

    private static ApiClass readClass(ZipFile jar, Map<String, ApiClass> classes, String owner) throws IOException {
        if (classes.containsKey(owner)) return classes.get(owner);
        var entry = jar.getEntry(owner + ".class");
        try (var stream = entry != null ? jar.getInputStream(entry)
                : owner.startsWith(PREFIX) ? null
                : GtlAdditionsCompatibilityTest.class.getClassLoader().getResourceAsStream(owner + ".class")) {
            if (stream == null) {
                classes.put(owner, null);
                return null;
            }
            ApiClass definition = new ApiClass();
            new ClassReader(stream).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public void visit(int version, int access, String name, String signature,
                                  String superName, String[] interfaces) {
                    definition.parent = superName;
                    definition.interfaces = interfaces;
                }

                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor,
                                                 String signature, String[] exceptions) {
                    definition.methods.add(name + descriptor);
                    return null;
                }

                @Override
                public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                    definition.fields.add(name + ":" + descriptor);
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            classes.put(owner, definition);
            return definition;
        }
    }

    private static final class ApiClass {
        String parent;
        String[] interfaces;
        final Set<String> methods = new HashSet<>();
        final Set<String> fields = new HashSet<>();
    }
}
