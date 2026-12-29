package com.dishanhai.gt_shanhai.common.item;

import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.api.item.component.IAddInformation;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import net.minecraft.network.chat.Component;

import static com.dishanhai.gt_shanhai.GTDishanhaiRegistration.REGISTRATE;

/** Physical recoveries and the forecast issued at a working orbital controller. */
public final class StarfallItems {
    public static final ItemEntry<ComponentItem> DEBRIS = register("starfall_debris");
    public static final ItemEntry<ComponentItem> SINGULARITY = register("starfall_singularity");
    public static final ItemEntry<ComponentItem> NEUTRON = register("starfall_neutron");
    public static final ItemEntry<ComponentItem> SHROUD = register("starfall_shroud");
    public static final ItemEntry<ComponentItem> RELIC = register("starfall_relic");
    public static final ItemEntry<ComponentItem> PREDICTION = register("starfall_prediction");

    private StarfallItems() {}

    static void init() {
        // Load this group in the same registration phase as the other GTSH items.
    }

    private static ItemEntry<ComponentItem> register(String id) {
        return REGISTRATE.item(id, ComponentItem::create)
                .onRegister(GTItems.attach((IAddInformation) (stack, level, lines, flag) ->
                        lines.add(Component.translatable(stack.getDescriptionId() + ".tooltip"))))
                .model(NonNullBiConsumer.noop()).register();
    }
}
