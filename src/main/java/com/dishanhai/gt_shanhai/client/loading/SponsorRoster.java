package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.loading.SponsorCredits.Credit;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

/** Read-only local display data. No fetch or publication runs in the client. */
final class SponsorRoster {
    static final long MAX_FEN = 6600L;
    static final SponsorRoster INSTANCE = new SponsorRoster(SponsorCredits.bundled());
    private final List<Credit> offline;
    private List<Credit> visible;
    private long sessionId;

    SponsorRoster(List<Credit> offline) {
        this.offline = List.copyOf(offline);
    }

    boolean hasCredits() {
        return !offline.isEmpty();
    }

    List<Credit> session(long id) {
        if (visible == null || sessionId != id) {
            visible = ordered(offline, ThreadLocalRandom.current());
            sessionId = id;
        }
        return visible;
    }

    static List<Credit> ordered(List<Credit> credits, Random random) {
        var max = new ArrayList<Credit>();
        var reached = new ArrayList<Credit>();
        var others = new ArrayList<Credit>();
        for (Credit credit : credits) {
            if (credit.tiers().stream().anyMatch(t -> "max".equals(t.key()))) {
                max.add(credit);
            } else if (new BigDecimal(credit.amount()).movePointRight(2).longValueExact() >= MAX_FEN) {
                reached.add(credit);
            } else {
                others.add(credit);
            }
        }
        Collections.shuffle(max, random);
        Collections.shuffle(reached, random);
        Collections.shuffle(others, random);
        max.addAll(reached);
        max.addAll(others);
        return List.copyOf(max);
    }
}
