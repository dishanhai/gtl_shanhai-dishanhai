package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide.Kind;
import com.dishanhai.gt_shanhai.integration.jade.provider.HatchJadeProvider.Source;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ui.IElement;
import snownee.jade.impl.Tooltip;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

class HatchJadeProviderTest {
    private static final String DIMENSION = "minecraft:overworld";
    private static final BlockPos POS = new BlockPos(3, 64, -8);
    private static final ResourceLocation BUS = new ResourceLocation("gt_shanhai", "me_requestable_input_bus");
    private static final ResourceLocation FLUID = new ResourceLocation("gt_shanhai", "me_requestable_input_hatch");
    private static final ResourceLocation THREAD = new ResourceLocation("gt_shanhai", "recipe_thread_hatch");

    @Test
    void matchingNativeMessagesMayHideOnlyTheEquivalentSupplement() {
        var payload = new CompoundTag();
        payload.putInt("proxyCount", 2);
        var root = new CompoundTag();
        root.putInt("proxies", 1);
        var readings = new HatchReadings();
        readings.row("proxies", 2);
        readings.row("patterns", 1000);
        var uid = new ResourceLocation("gtceu", "me_pattern_buffer");
        var tooltip = new Tooltip();
        String text = Component.translatable("gtceu.top.proxies_bound", 2).getString();
        tooltip.add(element(uid, text));
        HatchJadeProvider.omitDuplicates(Kind.PATTERN, tooltip, root, payload, readings);
        assertEquals(2, readings.rows().size());
        root.putInt("proxies", 2);
        HatchJadeProvider.omitDuplicates(Kind.PATTERN, new Tooltip(), root, payload, readings);
        assertEquals(2, readings.rows().size());
        HatchJadeProvider.omitDuplicates(Kind.PATTERN, tooltip, root, payload, readings);
        assertEquals(1, readings.rows().size());
        assertEquals(HatchReadings.text("patterns"), readings.rows().getFirst().label());
        assertEquals(text, tooltip.get(uid).getFirst().getMessage());
    }

    @Test
    void anOldRendererCannotPresentReadingsForTheNextAccessor() {
        var original = accessor(POS);
        assertFalse(HatchJadeProvider.staleFrame(original, original));
        assertFalse(HatchJadeProvider.staleFrame(original, null));
        assertTrue(HatchJadeProvider.staleFrame(original, accessor(POS.above())));
        assertTrue(HatchJadeProvider.staleFrame(original, accessor(POS)));
    }

    @Test
    void retainLegacyRowsWhenThereIsNoEnvelopeOrOnlyTheSchemaHasChanged() {
        var source = Source.forKind(Kind.BUS);
        var root = packet(BUS, source);
        var tooltip = new Tooltip();
        var row = element(source.uid());
        tooltip.add(row);
        root.getCompound(HatchJadeData.DATA).putString("futureField", "v2");
        assertNull(HatchJadeData.read(root, DIMENSION, BUS, POS));
        HatchJadeProvider.discardStaleSource(tooltip, root, DIMENSION, BUS, POS);
        assertSame(row, tooltip.get(source.uid()).getFirst());

        root.remove(HatchJadeData.DATA);
        HatchJadeProvider.discardStaleSource(tooltip, root, DIMENSION, FLUID, POS);
        assertSame(row, tooltip.get(source.uid()).getFirst());
        assertSame(root.getCompound(source.key()), source.visible(tooltip, root));
        assertNull(source.visible(new Tooltip(), root));
    }

    @Test
    void dropOnlyThePreviousHatchSourceEvenWhenTheNewHatchUsesADifferentProvider() {
        var ae = Source.forKind(Kind.BUS);
        var thread = Source.forKind(Kind.THREAD);
        var diagnostic = new ResourceLocation("gtlcore", "wireless_ae_network_provider");
        var tooltip = new Tooltip();
        var retained = element(diagnostic);
        tooltip.add(element(thread.uid()));
        tooltip.append(retained);
        tooltip.add(element(ae.uid()));
        HatchJadeProvider.discardStaleSource(tooltip, packet(THREAD, thread), DIMENSION, FLUID, POS);
        assertTrue(tooltip.get(thread.uid()).isEmpty());
        assertEquals(1, tooltip.get(ae.uid()).size());
        assertSame(retained, tooltip.get(diagnostic).getFirst());

        HatchJadeProvider.discardStaleSource(tooltip, packet(BUS, ae), DIMENSION, FLUID, POS);
        assertTrue(tooltip.get(ae.uid()).isEmpty());
        assertSame(retained, tooltip.get(diagnostic).getFirst());
    }

    @Test
    void matchingBlockIdDoesNotExcuseTheWrongDimensionOrPosition() {
        var source = Source.forKind(Kind.BUS);
        var root = packet(BUS, source);
        var tooltip = new Tooltip();
        tooltip.add(element(source.uid()));
        HatchJadeProvider.discardStaleSource(tooltip, root, "minecraft:the_nether", BUS, POS);
        assertTrue(tooltip.isEmpty());
        tooltip.add(element(source.uid()));
        HatchJadeProvider.discardStaleSource(tooltip, root, DIMENSION, BUS, POS.above());
        assertTrue(tooltip.isEmpty());

        root.remove(source.key());
        tooltip.add(element(source.uid()));
        HatchJadeProvider.discardStaleSource(tooltip, root, DIMENSION, FLUID, POS);
        assertEquals(1, tooltip.size());
    }

    private static CompoundTag packet(ResourceLocation id, Source source) {
        var envelope = new CompoundTag();
        envelope.putString("dimension", DIMENSION);
        envelope.putString("id", id.toString());
        envelope.putLong("pos", POS.asLong());
        envelope.putBoolean("installed", true);
        var root = new CompoundTag();
        root.put(HatchJadeData.DATA, envelope);
        var payload = new CompoundTag();
        payload.putBoolean("enabled", true);
        root.put(source.key(), payload);
        return root;
    }

    private static BlockAccessor accessor(BlockPos pos) {
        return (BlockAccessor) Proxy.newProxyInstance(BlockAccessor.class.getClassLoader(),
                new Class<?>[]{BlockAccessor.class}, (self, method, args) -> method.getName().equals("getPosition") ? pos : null);
    }

    private static IElement element(ResourceLocation id) {
        return element(id, null);
    }

    private static IElement element(ResourceLocation id, String message) {
        return (IElement) Proxy.newProxyInstance(IElement.class.getClassLoader(), new Class<?>[]{IElement.class},
                (self, method, args) -> switch (method.getName()) {
                    case "getTag" -> id;
                    case "getMessage" -> message;
                    case "getAlignment" -> IElement.Align.LEFT;
                    default -> null;
                });
    }
}
