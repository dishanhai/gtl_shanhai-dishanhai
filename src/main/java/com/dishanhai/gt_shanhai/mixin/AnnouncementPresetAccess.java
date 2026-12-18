package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.sh_better_ui.kernel.api.ConfigKey;
import com.dishanhai.sh_better_ui.kernel.api.UIConfigCenter;
import com.dishanhai.sh_common_lib.api.client.announcement.AnnouncementAppearance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read the existing SHCLIB setting without creating a second preference. */
@Mixin(value = AnnouncementAppearance.class, remap = false)
public interface AnnouncementPresetAccess {
    @Accessor("configs")
    static UIConfigCenter gtShanhai$configs() { throw new AssertionError(); }

    @Accessor("PRESET")
    static ConfigKey<?> gtShanhai$preset() { throw new AssertionError(); }
}
