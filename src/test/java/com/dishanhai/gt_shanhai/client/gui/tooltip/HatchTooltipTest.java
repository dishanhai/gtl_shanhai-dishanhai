package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide;
import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide.Kind;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import com.mojang.datafixers.util.Either;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HatchTooltipTest {
    @ParameterizedTest
    @EnumSource(Kind.class)
    void foldingOnlyRemovesTheGuideForTheHoveredPart(Kind kind) {
        var guide = new HatchGuide(kind, 9);
        var originalName = Component.literal("Custom item");
        var image = new TooltipComponent() {};
        var external = Component.translatable("other.info");
        var withDetails = guide.purpose().copy().append(Component.literal(" 4 kB"));
        var unrelated = HatchGuide.text("jade.capacity");
        var attribution = Component.translatable("tooltip.gt_shanhai.attribution.added");
        var rows = new ArrayList<Either<FormattedText, TooltipComponent>>();
        rows.add(Either.left(originalName));
        rows.add(Either.right(image));
        rows.add(Either.left(external));
        for (var line : guide.nativeLines()) rows.add(Either.left(line));
        rows.add(Either.left(withDetails));
        rows.add(Either.left(unrelated));
        rows.add(Either.left(attribution));
        HatchTooltip.insert(rows, guide, List.of(Either.left(originalName), Either.left(guide.socket())));
        assertEquals(7, rows.size());
        assertSame(originalName, rows.getFirst().left().orElseThrow());
        assertEquals(guide.socket(), rows.get(1).left().orElseThrow());
        assertSame(image, rows.get(2).right().orElseThrow());
        assertSame(external, rows.get(3).left().orElseThrow());
        assertSame(withDetails, rows.get(4).left().orElseThrow());
        assertSame(unrelated, rows.get(5).left().orElseThrow());
        assertSame(attribution, rows.getLast().left().orElseThrow());
    }

    @Test
    void remappedGuideHintRetainsItsBindingAndUnrelatedProgressIsUntouched() {
        var theme = TooltipTheme.material(TooltipTypes.Density.ENGINEERING, HatchTooltip.ACCENT, false);
        var key = Component.translatable("key.keyboard.p").withStyle(ChatFormatting.GRAY);
        var hint = Component.translatable("guideme.guidebook.HoldToShow", key).withStyle(ChatFormatting.DARK_GRAY);
        var styled = HatchTooltip.auxiliary(hint, theme, "zh_cn");
        assertSame(key, ((TranslatableContents) styled.getContents()).getArgs()[0]);
        assertEquals(theme.secondary() & 0xffffff, styled.getStyle().getColor().getValue());
        var progress = Component.literal("|||").append(Component.literal("|||").withStyle(ChatFormatting.DARK_GRAY));
        assertSame(progress, HatchTooltip.auxiliary(progress, theme, "en_us"));
        var extended = hint.copy().append(" + info");
        assertSame(extended, HatchTooltip.auxiliary(extended, theme, "zh_tw"));
        assertSame(hint, HatchTooltip.auxiliary(hint, theme, "de_de"));
    }

    @Test
    void socketLegendKeepsBothNativeColorsAndOnlyTranslatesPlainStockLines() {
        var theme = TooltipTheme.material(TooltipTypes.Density.ENGINEERING, HatchTooltip.ACCENT, false);
        for (boolean open : List.of(true, false)) {
            String key = "tooltip.gtlcore.socket_preview." + (open ? "available" : "occupied");
            var color = open ? ChatFormatting.AQUA : ChatFormatting.GOLD;
            var legend = Component.translatable(key).withStyle(color);
            for (var locale : List.of("zh_tw", "en_us", "zh_cn", "fr_fr")) {
                var marked = HatchTooltip.auxiliary(legend, theme, locale);
                assertEquals(legend.getStyle().getColor(), marked.getStyle().getColor());
                var expected = locale.equals("fr_fr") ? legend : HatchGuide.text(open ? "action.free" : "action.blocked");
                assertEquals(expected.getContents(), marked.getSiblings().getFirst().getContents());
            }
            for (var custom : List.of(legend.copy().append(" · external"), legend.copy().withStyle(ChatFormatting.BOLD),
                    Component.translatableWithFallback(key, "Pack legend").withStyle(color),
                    Component.translatable(key, 3).withStyle(color))) {
                assertSame(custom, HatchTooltip.auxiliary(custom, theme, "zh_tw"));
            }
        }
    }

    @Test
    void onlyTheMatchingMountingHintsAreMovedToTheConnectionSection() {
        var allowed = Component.translatable("tooltip.gt_shanhai.stellar_pattern_admission.allowed");
        assertTrue(HatchTooltip.mountNote(Kind.PATTERN, allowed));
        assertTrue(HatchTooltip.mountNote(Kind.PROXY, allowed));
        assertFalse(HatchTooltip.mountNote(Kind.HUB, allowed));
        assertFalse(HatchTooltip.mountNote(Kind.PATTERN, allowed.copy().append(" / custom")));
        assertFalse(HatchTooltip.mountNote(Kind.PATTERN, Component.translatable("tooltip.gt_shanhai.stellar_pattern_admission.blocked")));
        assertTrue(HatchTooltip.mountNote(Kind.HUB, Component.translatable("gt_shanhai.primordial.engine.part.maintenance")));
    }
}
