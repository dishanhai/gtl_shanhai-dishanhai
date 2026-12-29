package com.dishanhai.gt_shanhai.client.renderer.hostfx;

/** A dimension key can be reused by another connection or save. Only object identity owns the ledger. */
final class HostFxLevelScope<L> {
    private final Runnable release;
    private L owner;

    HostFxLevelScope(Runnable release) {
        this.release = release;
    }

    boolean owns(L level) {
        return level != null && owner == level;
    }

    void bind(L level) {
        if (owner == level) return;
        if (owner != null) {
            owner = null;
            release.run();
        }
        owner = level;
    }

    void unload(L level) {
        if (owns(level)) bind(null);
    }
}
