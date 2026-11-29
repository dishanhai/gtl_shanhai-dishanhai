// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api;

public interface IMultiCapacity {
   void setCapacity(int index, long capacity);

   long getCapacity(int index);
}
