// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.gui;

public interface IPhantomAmountWidget<T> {
   long getAmount(int slot);

   void setAmount(int slot, long capacity);

   T getPhantomStack(int slot);
}
