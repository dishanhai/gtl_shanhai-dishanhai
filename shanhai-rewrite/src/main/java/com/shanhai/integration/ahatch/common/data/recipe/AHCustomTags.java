// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.common.data.recipe;

import com.gregtechceu.gtceu.api.data.tag.TagUtil;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

public class AHCustomTags {
   public static final TagKey<Item> ADAPTIVE_NET_ENERGY_OUT = TagUtil.createItemTag("adaptive_net/energy_out");
   public static final TagKey<Item> ADAPTIVE_NET_ENERGY_IN = TagUtil.createItemTag("adaptive_net/energy_in");
   public static final TagKey<Item> ADAPTIVE_NET_LASER_OUT = TagUtil.createItemTag("adaptive_net/laser_out");
   public static final TagKey<Item> ADAPTIVE_NET_LASER_IN = TagUtil.createItemTag("adaptive_net/laser_in");
}
