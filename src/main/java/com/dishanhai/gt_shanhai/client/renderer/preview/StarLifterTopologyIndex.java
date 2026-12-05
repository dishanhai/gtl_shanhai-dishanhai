package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInstallation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Name lookup shared by sound transitions, baked chunk geometry and material texture transfers. */
final class StarLifterTopologyIndex {
    private final Map<String, StarLifterInstallation> sites;

    StarLifterTopologyIndex(List<StarLifterInstallation> installations) {
        sites = new HashMap<>(installations.size());
        for (var site : installations) sites.put(site.name(), site);
    }

    StarLifterInstallation find(String name) { return sites.get(name); }

    boolean shellChanged(StarLifterInstallation site) {
        if (!site.isController()) return false;
        var other = find(site.name());
        return other == null || !other.center().equals(site.center()) || other.heading() != site.heading();
    }

    StarLifterInstallation materialSuccessor(StarLifterInstallation site, int slots) {
        var other = find(site.name());
        return other != null && other.startTick() == site.startTick()
                && other.materials() != null && other.materials().size() == slots ? other : null;
    }
}
