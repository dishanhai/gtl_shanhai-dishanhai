// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.buildinggadgets;

import com.direwolf20.buildinggadgets2.setup.Registration;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.RegistryObject;

public class BuildingGadgetRegistration extends Registration {
   public static final RegistryObject<Item> CopyPaste_Gadget_GT = ITEMS.register("gadget_copy_paste_gt", GadgetCopyPasteGT::new);

   public static void init() {
   }
}
