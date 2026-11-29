// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api;

public interface IConfigTransfer<P, C, T> extends IMultiCapacity {
   void newCapacity(long capacity);

   void newCapacity(int index, long capacity);

   boolean isTruncate(int index, long capacity);

   default void init() {
   }

   P getLockedRef();

   C getIndexLocked(int index);

   void setLocked(boolean locked, int index, T stack);

   void setLocked(boolean locked, int index);

   boolean isLocked(int index);
}
