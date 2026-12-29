package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.item.PatternNotConsumableFilter;
import com.dishanhai.gt_shanhai.testutil.MixinConfigs;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import sun.misc.Unsafe;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.dishanhai.gt_shanhai.mixin.RecipeThreadTimingMixinCompatibilityTest.read;
import static org.junit.jupiter.api.Assertions.*;

/** Execute the production return hooks and Core's handler getter with stand-ins for in-world machines. */
public class PatternSlotConsumptionTest {
    private static final String SH = "com/dishanhai/gt_shanhai/";
    private static final String MIXIN = SH + "mixin/MEPatternRecipeHandlePartVirtualProviderMixin";
    private static final String ACCESSOR = SH + "mixin/MEPatternBufferProxyAccessor";
    private static final String PART = "org/gtlcore/gtlcore/api/machine/trait/MEPatternRecipeHandlePart";
    private static final String HANDLER = "org/gtlcore/gtlcore/api/capability/IMERecipeHandler";
    private static final String MATCH = "org/gtlcore/gtlcore/api/recipe/RecipeRunner$InputMatch";
    private static final String AE = "org/gtlcore/gtlcore/common/machine/multiblock/part/ae/";
    private static final String ARGS = "(" + Type.getDescriptor(GTRecipe.class) + Type.getDescriptor(Reference2ObjectMap.class);

    public interface Access {
        boolean gtShanhai$stripVirtualTargetsInSlot(int slot);
    }

    public interface Proxy {
        Object gtShanhai$getBoundBuffer();
    }

    public record Handler(Object machine) {
        public Object getMachine() { return machine; }
    }

    public static class Buffer implements Access {
        final List<Integer> slots = new ArrayList<>();
        final List<Object> recipes = new ArrayList<>();
        boolean fail;

        public boolean gtShanhai$stripVirtualTargetsInSlot(int slot) {
            slots.add(slot);
            recipes.add(activeRecipe());
            if (fail) throw new IllegalStateException("test cleanup failure");
            return true;
        }
    }

    private final Buffer buffer = new Buffer();
    private Object hook;
    private Method handle, consume;

    @BeforeEach void loadHooks() throws Exception {
        var mixin = read(MIXIN);
        var getter = read(PART).methods.stream().filter(m -> m.name.equals("getMERecipeHandlers")).findFirst().orElseThrow();
        assertTrue(mixin.methods.removeIf(m -> m.name.equals(getter.name) && m.desc.equals(getter.desc)));
        mixin.methods.add(getter);
        mixin.access &= ~Opcodes.ACC_ABSTRACT;
        mixin.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "handlers", "[L" + HANDLER + ";", null, null));
        var writer = new ClassWriter(0);
        String generated = Type.getInternalName(getClass()) + "$Hook";
        mixin.accept(new ClassRemapper(writer, new SimpleRemapper(Map.of(
                MIXIN, generated, PART, generated,
                HANDLER, Type.getInternalName(Handler.class),
                "com/gregtechceu/gtceu/api/machine/trait/MachineTrait", Type.getInternalName(Handler.class),
                "com/gregtechceu/gtceu/api/machine/MetaMachine", "java/lang/Object",
                ACCESSOR, Type.getInternalName(Proxy.class),
                AE + "MEPatternBufferPartMachineBase", "java/lang/Object",
                SH + "common/machine/part/StellarSuperPatternBufferPartMachine", Type.getInternalName(Buffer.class),
                SH + "common/item/VirtualPatternBufferMachineAccess", Type.getInternalName(Access.class)))));
        byte[] bytes = writer.toByteArray();
        var type = new ClassLoader(getClass().getClassLoader()) {
            Class<?> load() { return defineClass(null, bytes, 0, bytes.length); }
        }.load();
        hook = type.getConstructor().newInstance();
        bind(new Handler(buffer), new Handler(buffer));
        handle = returnHook(type, "handleRecipe", "ZZ");
        consume = returnHook(type, "consumeSlot", "I");
    }

    private void bind(Handler item, Handler fluid) throws Exception {
        hook.getClass().getField("handlers").set(hook, new Handler[]{item, fluid});
    }

    private static Method returnHook(Class<?> type, String name, String suffix) {
        List<Method> hooks = Arrays.stream(type.getDeclaredMethods()).filter(m -> m.isAnnotationPresent(Inject.class)
                && Arrays.asList(m.getAnnotation(Inject.class).method()).contains(name)).toList();
        assertEquals(1, hooks.size(), name);
        Method hook = hooks.getFirst();
        var annotation = hook.getAnnotation(Inject.class);
        assertEquals("RETURN", annotation.at()[0].value());
        assertFalse(annotation.cancellable());
        if (name.equals("consumeSlot")) assertEquals(0, annotation.require(), "Legacy Core has no consumeSlot");
        assertEquals(ARGS + suffix + Type.getDescriptor(CallbackInfoReturnable.class) + ")V", Type.getMethodDescriptor(hook));
        hook.setAccessible(true);
        return hook;
    }

    @Test void coreUsesSeparatePaymentMethodsWithoutDelegatingToEachOther() throws Exception {
        assertTrue(MixinConfigs.readAll().contains("\"MEPatternRecipeHandlePartVirtualProviderMixin\""));
        ClassNode part = read(PART);
        MethodNode legacy = part.methods.stream().filter(m -> m.name.equals("handleRecipe")).findFirst().orElseThrow();
        assertEquals(ARGS + "ZZ)I", legacy.desc);
        assertEquals(0, calls(legacy, "consumeSlot").size());
        if (System.getProperty("gtsh.gtl40Mods") == null && getClass().getClassLoader().getResource(MATCH + ".class") == null) {
            assertFalse(part.methods.stream().anyMatch(m -> m.name.equals("consumeSlot")));
            return;
        }
        MethodNode direct = part.methods.stream().filter(m -> m.name.equals("consumeSlot")).findFirst().orElseThrow();
        assertEquals(ARGS + "I)Z", direct.desc);
        assertEquals(0, calls(direct, "handleRecipe").size());
        var extract = read(MATCH).methods.stream().filter(m -> m.name.equals("extract")).findFirst().orElseThrow();
        assertEquals(List.of(direct.desc), calls(extract, "consumeSlot"));
    }

    private static List<String> calls(MethodNode method, String name) {
        return Arrays.stream(method.instructions.toArray()).filter(i -> i instanceof MethodInsnNode m
                && m.owner.equals(PART) && m.name.equals(name)).map(i -> ((MethodInsnNode) i).desc).toList();
    }

    @Test void proxyForwardsItsSlotToTheAlreadyBoundBuffer() throws Exception {
        var proxy = read(AE + "MEPatternBufferProxyPartMachine");
        String bufferType = "L" + AE + "MEPatternBufferPartMachineBase;";
        assertTrue(proxy.fields.stream().anyMatch(f -> f.name.equals("buffer") && f.desc.equals(bufferType)));
        assertTrue(MixinConfigs.readAll().contains("\"MEPatternBufferProxyAccessor\""));
        assertTrue(read(ACCESSOR).methods.stream().anyMatch(m -> m.name.equals("gtShanhai$getBoundBuffer")
                && m.desc.equals("()" + bufferType)));
        var forward = read(AE + "MEPatternBufferProxyRecipeHandler").methods.stream()
                .filter(m -> m.name.equals("meHandleRecipeInner")).findFirst().orElseThrow();
        var call = Arrays.stream(forward.instructions.toArray()).filter(i -> i instanceof MethodInsnNode m
                && m.name.equals("meHandleRecipeInner")).findFirst().orElseThrow();
        assertTrue(call.getPrevious() instanceof VarInsnNode load && load.getOpcode() == Opcodes.ILOAD && load.var == 4);

        GTRecipe recipe = recipe("macerator");
        bind(null, new Handler((Proxy) () -> null));
        consumed(recipe, 4, true);
        bind(null, new Handler((Proxy) () -> (Access) slot -> fail("Foreign buffer must stay untouched")));
        consumed(recipe, 5, true);
        bind(null, new Handler((Proxy) () -> buffer));
        consumed(recipe, 6, false);
        handled(recipe, true, 6);
        consumed(recipe, 6, true);
        handled(recipe, false, 7);
        assertEquals(List.of(6, 7), buffer.slots);
        assertNull(activeRecipe());
    }

    @Test void onlySuccessfulRealPaymentsCleanTheSelectedSlotOnce() throws Exception {
        GTRecipe recipe = recipe("macerator");
        handled(recipe, true, 9);
        handled(recipe, false, -1);
        consumed(recipe, 9, false);
        consumed(recipe, -1, true);
        GTRecipe auxiliary = recipe("dummy");
        handled(auxiliary, false, 3);
        consumed(auxiliary, 3, true);
        assertTrue(buffer.slots.isEmpty());
        assertNull(activeRecipe());
        consumed(recipe, 9, true);
        assertEquals(List.of(9), buffer.slots);
        assertNull(activeRecipe());
        handled(recipe, false, 0);
        assertEquals(List.of(9, 0), buffer.slots);
        assertSame(recipe, buffer.recipes.getFirst());
        assertSame(recipe, buffer.recipes.getLast());
        assertNull(activeRecipe());
    }

    @Test void failedCleanupReleasesTheRecipeContext() throws Exception {
        GTRecipe recipe = recipe("macerator");
        buffer.fail = true;
        var failure = assertThrows(InvocationTargetException.class, () -> consumed(recipe, 5, true));
        assertInstanceOf(IllegalStateException.class, failure.getCause());
        assertEquals(List.of(5), buffer.slots);
        assertNull(activeRecipe());
    }

    private void handled(GTRecipe recipe, boolean simulate, int result) throws Exception {
        handle.invoke(hook, recipe, null, simulate, true, new CallbackInfoReturnable<Integer>("handleRecipe", false, result));
    }

    private void consumed(GTRecipe recipe, int slot, boolean success) throws Exception {
        consume.invoke(hook, recipe, null, slot, new CallbackInfoReturnable<Boolean>("consumeSlot", false, success));
    }

    private static Object activeRecipe() {
        try {
            var field = PatternNotConsumableFilter.class.getDeclaredField("ACTIVE_RECIPE");
            field.setAccessible(true);
            return ((ThreadLocal<?>) field.get(null)).get();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static GTRecipe recipe(String typeId) throws Exception {
        var field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Unsafe unsafe = (Unsafe) field.get(null);
        var type = (GTRecipeType) unsafe.allocateInstance(GTRecipeType.class);
        unsafe.putObject(type, unsafe.objectFieldOffset(GTRecipeType.class.getField("registryName")),
                new ResourceLocation("gtceu", typeId));
        return new GTRecipe(type, new ResourceLocation("gt_shanhai", "slot_test"), new HashMap<>(), new HashMap<>(),
                new HashMap<>(), new HashMap<>(), Map.of(), Map.of(), Map.of(), Map.of(),
                List.of(), List.of(), new CompoundTag(), 20, false);
    }
}
