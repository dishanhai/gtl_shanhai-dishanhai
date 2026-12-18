package com.dishanhai.gt_shanhai.client.gui.terminal;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class AnnouncementTypefaceTest {
    @Test void keepsOriginalWhenUnavailableOrAnySpanRequiresAnotherFace() {
        var heading = Component.literal("甲𠮷").withStyle(s -> s.withBold(true));
        assertSame(heading, AnnouncementTypeface.heading(heading));
        assertSame(heading, AnnouncementTypeface.heading(heading, cp -> cp != 0x20BB7));
        heading.append(Component.literal("X").withStyle(s -> s.withFont(new ResourceLocation("test", "icon"))));
        assertSame(heading, AnnouncementTypeface.heading(heading, cp -> true));
    }

    @Test void removesOnlyHeadingBoldAndPreservesRichChildren() {
        var link = new ClickEvent(ClickEvent.Action.CHANGE_PAGE, "chapter");
        var detail = Component.literal("GTSH").withStyle(s -> s.withClickEvent(link).withBold(true));
        var heading = Component.literal("星辰 ").withStyle(s -> s.withBold(true)).append(detail);
        var styled = AnnouncementTypeface.heading(heading, cp -> true);
        assertEquals(heading.getString(), styled.getString());
        assertEquals(AnnouncementTypeface.ID, styled.getStyle().getFont());
        assertFalse(styled.getStyle().isBold());
        assertEquals(Style.DEFAULT_FONT, heading.getStyle().getFont());
        assertTrue(heading.getStyle().isBold());
        assertEquals(link, styled.getSiblings().getFirst().getStyle().getClickEvent());
        assertTrue(styled.getSiblings().getFirst().getStyle().isBold());
    }

    @Test void independentAliasRollsBackWithoutChangingChaos() {
        var table = new HashMap<ResourceLocation, Object>();
        var chaos = new Object();
        var serif = new Object();
        table.put(ChaosSystemFace.ID, chaos);
        var id = AnnouncementTypeface.ID;
        assertFalse(ChaosModernUiFace.writeAndVerify(table, id, serif, () -> chaos));
        assertFalse(table.containsKey(id));
        assertTrue(ChaosModernUiFace.writeAndVerify(table, id, serif, () -> table.get(id)));
        assertSame(serif, table.get(id));
        assertSame(chaos, table.get(ChaosSystemFace.ID));
    }
}
