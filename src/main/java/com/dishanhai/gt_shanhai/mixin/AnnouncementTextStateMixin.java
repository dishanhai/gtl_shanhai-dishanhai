package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.AnnouncementTextAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/** Exposes only the reader viewport values needed by the GTSH editorial status line. */
@Pseudo
@Mixin(targets = "com.dishanhai.sh_common_lib.api.client.announcement.AnnouncementText", remap = false)
abstract class AnnouncementTextStateMixin implements AnnouncementTextAccess {
    @Shadow private int offset;

    @Shadow private int maxScroll() {
        throw new AssertionError();
    }

    @Override
    public int gtShanhai$offset() {
        return offset;
    }

    @Override
    public int gtShanhai$maxScroll() {
        return maxScroll();
    }
}
