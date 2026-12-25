package com.dishanhai.gt_shanhai.client.gui;

/** Read-only bridge for the shared announcement reader's current viewport state. */
public interface AnnouncementTextAccess {
    int gtShanhai$offset();

    int gtShanhai$maxScroll();
}
