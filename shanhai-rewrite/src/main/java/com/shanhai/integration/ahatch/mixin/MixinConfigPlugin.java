// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.mixin;

import java.util.List;
import java.util.Set;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public class MixinConfigPlugin implements IMixinConfigPlugin {
   private static ModList modList = ModList.get();
   private static LoadingModList loadingModList = LoadingModList.get();

   public void onLoad(String mixinPackage) {
   }

   public String getRefMapperConfig() {
      return "";
   }

   public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
      if (mixinClassName.contains("buildinggadgets")) {
         return this.isModLoaded("buildinggadgets2");
      } else if (mixinClassName.contains("Monitor")) {
         return this.isModLoaded("expatternprovider");
      } else {
         return mixinClassName.contains("ItemRendererMixin") ? !this.isModLoaded("biggerstacks") : true;
      }
   }

   private boolean isModLoaded(String modid) {
      return modList != null ? modList.isLoaded(modid) : loadingModList.getModFileById(modid) != null;
   }

   public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
   }

   public List<String> getMixins() {
      return List.of();
   }

   public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
   }

   public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
   }
}
