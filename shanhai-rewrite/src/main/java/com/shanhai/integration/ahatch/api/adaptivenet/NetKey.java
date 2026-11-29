// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.adaptivenet;

import java.util.UUID;
import javax.annotation.Nonnull;
import joptsimple.internal.Strings;
import net.minecraft.nbt.CompoundTag;

public record NetKey(@Nonnull String type, long freq, UUID owner) {
   @Override
   public String toString() {
      return "$" + (Strings.isNullOrEmpty(this.type) ? "empty" : this.type) + "#" + this.freq + "@" + this.owner;
   }

   public CompoundTag toTag() {
      CompoundTag tag = new CompoundTag();
      tag.putString("type", this.type);
      tag.putLong("adaptive_net_frequency", this.freq);
      tag.putUUID("adaptive_net_uuid", this.owner);
      return tag;
   }
}
