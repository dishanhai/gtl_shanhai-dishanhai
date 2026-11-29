// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch;

import com.gregtechceu.gtceu.api.addon.GTAddon;
import com.gregtechceu.gtceu.api.addon.IGTAddon;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import com.lowdragmc.lowdraglib.LDLib;
import com.shanhai.integration.ahatch.common.AHRegistration;
import com.shanhai.integration.ahatch.common.data.recipe.AHRecipes;
import com.shanhai.integration.ahatch.integration.buildinggadgets.BuildingGadgetRecipes;
import com.shanhai.integration.ahatch.integration.gtlcore.ExGTLRecipes;
import java.util.function.Consumer;
import net.minecraft.data.recipes.FinishedRecipe;

@GTAddon
public class GTMAHGTAddon implements IGTAddon {
   public GTRegistrate getRegistrate() {
      return AHRegistration.registrate;
   }

   public void initializeAddon() {
   }

   public String addonModId() {
      return "gtmadvancedhatch";
   }

    public void addRecipes(Consumer<FinishedRecipe> provider) {
       // 2026-11-28：这三条链都可能在【运行期】抛异常 —— 典型是「某个 mod 没注册那么高电流的仓，
       // 数组元素为 null」⇒ `inputItems(null, n)` 在 `MachineDefinition#asStack(int)` 上 NPE。
       // 而本方法是在 GTRecipes.recipeAddition 的【单个 List.forEach】里被调用的，
       // 不兜住的话一次 NPE 会把【后面所有 addon 的配方】一起中断，
       // 玩家看到的就是「JEI 里没有这些机器的配方」。
       // ⇒ 三条各自兜住：谁炸谁少配方，不影响别人（实测 ExGTLRecipes 在 GTLMachines 的高电流仓上就炸）。
       safeRun("AHRecipes", () -> AHRecipes.initRecipes(provider));
       if (LDLib.isModLoaded("gtlcore")) {
          safeRun("ExGTLRecipes", () -> ExGTLRecipes.initRecipes(provider));
       }

       if (LDLib.isModLoaded("buildinggadgets2")) {
          safeRun("BuildingGadgetRecipes", () -> BuildingGadgetRecipes.initRecipes(provider));
       }
    }

    private static void safeRun(String chain, Runnable body) {
       try {
          body.run();
       } catch (Throwable t) {
          GTMAdvancedHatch.LOGGER.error("[SHANHAI-AHATCH] recipe_chain_failed chain={} err={}", chain, t.toString());
       }
    }
}
