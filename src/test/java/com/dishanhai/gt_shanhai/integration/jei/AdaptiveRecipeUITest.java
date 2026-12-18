package com.dishanhai.gt_shanhai.integration.jei;

// Author: dishanhai

import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.io.DataInputStream;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AdaptiveRecipeUITest {
    @Test
    void keepsRoomForTheLastPartialRow() {
        assertEquals(0, AdaptiveRecipeUI.sectionHeight(0, 6));
        assertEquals(29, AdaptiveRecipeUI.sectionHeight(1, 6));
        assertEquals(29, AdaptiveRecipeUI.sectionHeight(6, 6));
        assertEquals(47, AdaptiveRecipeUI.sectionHeight(7, 6));
        assertEquals(389, AdaptiveRecipeUI.sectionHeight(121, 6));
    }

    @Test
    void jeiOnlyHitsTheRowCurrentlyInsideTheViewport() {
        var viewport = new AdaptiveRecipeUI.ScrollViewport(12, 40, 18, 18);
        var firstRow = new WidgetGroup(0, 0, 18, 18);
        var lastRow = new WidgetGroup(0, 18, 18, 18);
        var first = new Widget(0, 0, 18, 18);
        var last = new Widget(0, 0, 18, 18);
        firstRow.addWidget(first);
        lastRow.addWidget(last);
        viewport.addWidget(firstRow);
        viewport.addWidget(lastRow);

        var drawable = (IRecipeSlotDrawable) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { IRecipeSlotDrawable.class }, (proxy, method, args) -> null);
        var firstJeiSlot = new AdaptiveRecipeJeiSlot(first, drawable);
        var lastJeiSlot = new AdaptiveRecipeJeiSlot(last, drawable);
        assertTrue(firstJeiSlot.getSlotUnderMouse(4, 16).isPresent());
        assertTrue(lastJeiSlot.getSlotUnderMouse(4, 34).isEmpty());

        viewport.setScrollYOffset(9);
        assertTrue(firstJeiSlot.getSlotUnderMouse(4, 8).isEmpty());
        assertTrue(lastJeiSlot.getSlotUnderMouse(4, 29).isEmpty());

        viewport.mouseWheelMove(4, 16, -1);
        assertEquals(18, viewport.getScrollYOffset());
        assertTrue(firstJeiSlot.getSlotUnderMouse(4, 8).isEmpty());
        assertTrue(lastJeiSlot.getSlotUnderMouse(4, 16).isPresent());
        assertTrue(lastJeiSlot.getSlotUnderMouse(4, 34).isEmpty());
    }

    @Test
    void centeredTemplatesAlignOutputWithTheWholeIntake() {
        for (int rows : new int[]{1, 2}) {
            var card = new WidgetGroup(0, 0, 198, 68);
            var in = new Widget(20, 5, 62, rows * 29).setId("adaptive_inputs");
            var out = new Widget(117, 5, 62, 29).setId("adaptive_outputs");
            var progress = new Widget(88, 15, 22, 20).setId("progress");
            card.addWidget(in);
            card.addWidget(out);
            card.addWidget(progress);
            AdaptiveRecipeUI.centerPanes(card, new Widget(20, 5, 62, 58), new Widget(117, 5, 62, 58));
            assertEquals(rows == 1 ? 19 : 5, in.getSelfPositionY());
            assertEquals(19, out.getSelfPositionY());
            int axis = progress.getSelfPositionY() + 10;
            assertEquals(34, axis);
            assertEquals(axis, in.getSelfPositionY() + in.getSizeHeight() * .5, .5);
            assertEquals(axis, out.getSelfPositionY() + out.getSizeHeight() * .5, .5);
        }
    }

    @Test
    void templatesProvideIndependentScrollRegionsAndProgress() throws Exception {
        var resources = Path.of("src/main/resources/assets");
        for (var template : Set.of("gtceu/ui/recipe_type/stellar_deconstruction.rtui",
                "gtceu/ui/recipe_type/stellar_plasma_spectroscopy.rtui",
                "gtceu/ui/recipe_type/millennium_generation.rtui",
                "gtceu/ui/recipe_type/millennium_synthesis.rtui",
                "gt_shanhai/ui/recipe_type/adaptive.rtui")) {
            try (var input = new DataInputStream(Files.newInputStream(resources.resolve(template)))) {
                var nbt = NbtIo.read(input);
                String type = Path.of(template).getFileName().toString().replace(".rtui", "");
                assertEquals("gtceu:" + type, nbt.getString("recipe_type"));
                var root = nbt.getCompound("root");
                if (type.startsWith("millennium_")) assertEquals("adaptive_centered", root.getString("id"));
                assertEquals(-1, input.read());
                var rootSize = root.getCompound("size");
                var ids = new HashSet<String>();
                int previousRight = 0;
                for (var child : root.getList("children", Tag.TAG_COMPOUND)) {
                    var data = ((net.minecraft.nbt.CompoundTag) child).getCompound("data");
                    var pos = data.getCompound("selfPosition");
                    var size = data.getCompound("size");
                    assertTrue(ids.add(data.getString("id")));
                    if (data.getString("id").startsWith("adaptive_")) {
                        assertTrue(size.getInt("width") >= 40, "two columns and the scrollbar");
                        assertTrue(size.getInt("height") >= 58, "item and fluid sections");
                    }
                    if (type.equals("stellar_plasma_spectroscopy") && data.getString("id").equals("adaptive_outputs")) {
                        int columns = (size.getInt("width") - 4) / 18;
                        assertTrue(AdaptiveRecipeUI.sectionHeight(35, columns) <= size.getInt("height"));
                    }
                    assertTrue(pos.getInt("x") >= previousRight);
                    assertTrue(pos.getInt("y") >= 0);
                    previousRight = pos.getInt("x") + size.getInt("width");
                    assertTrue(previousRight <= rootSize.getInt("width"));
                    assertTrue(pos.getInt("y") + size.getInt("height") <= rootSize.getInt("height"));
                }
                assertEquals(Set.of("adaptive_inputs", "progress", "adaptive_outputs"), ids);
            }
        }
    }
}
