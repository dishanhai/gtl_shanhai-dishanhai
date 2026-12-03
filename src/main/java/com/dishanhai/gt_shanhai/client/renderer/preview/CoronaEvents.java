package com.dishanhai.gt_shanhai.client.renderer.preview;

import static com.dishanhai.gt_shanhai.client.renderer.preview.CoronaProfile.Parameter.*;

/** Each event has a seeded time window, a fixed site for that window and its own envelope. */
final class CoronaEvents {
    enum Kind {
        FLARE(151, 27, 7), RECONNECTION(207, 38, 8),
        PROMINENCE_FORMATION(281, 80, 22), PROMINENCE_FALLBACK(307, 76, 5),
        MASS_EJECTION(403, 88, 13), WIND_SHOCK(181, 57, 10), CLUMP(139, 64, 18),
        PULSATION(233, 108, 28), FIELD_RECONFIGURATION(173, 64, 15);

        final int interval;
        final int duration;
        final int growth;

        Kind(int interval, int duration, int growth) {
            this.interval = interval;
            this.duration = duration;
            this.growth = growth;
        }
    }

    record Event(Kind kind, float x, float y, float z, float phase, float strength) {}
    private static final Kind[] KINDS = Kind.values();

    private CoronaEvents() {}

    static Event[] sample(CoronaProfile profile, long seed, double ticks, StarLifterEffects.Activity activity,
                          float coupling, Kind forced, double forcedSince) {
        var events = new Event[KINDS.length];
        float flare = profile.value(FLARE_FREQUENCY) * (.72f + .28f * activity.ignition());
        float magnetism = Math.min(1, profile.value(MAGNETIC_STRENGTH));
        float wind = Math.min(1, profile.value(WIND_VELOCITY) / 5);
        for (var kind : KINDS) {
            if (kind == forced) {
                events[kind.ordinal()] = event(forced, hash(seed + forced.ordinal()), ticks - forcedSince);
                continue;
            }
            if (CoronaInspector.solo) continue;
            float chance = switch (kind) {
                case FLARE -> flare;
                case RECONNECTION -> flare * magnetism * (.72f + activity.fault() * .28f);
                case PROMINENCE_FORMATION, PROMINENCE_FALLBACK -> flare * profile.value(LOOP_DENSITY);
                case MASS_EJECTION -> profile.value(ERUPTION_PROBABILITY) * (.65f + .35f * activity.load());
                case WIND_SHOCK -> wind * Math.min(.85f, profile.value(SHOCK_INTENSITY) * .33f);
                case CLUMP -> Math.min(.8f, profile.value(CLUMP_DENSITY) * profile.value(ASYMMETRY) * .35f);
                case PULSATION -> profile.value(PULSE_AMPLITUDE);
                case FIELD_RECONFIGURATION -> coupling * (.18f + .72f * activity.fault());
            };
            if (chance <= 0) continue;
            boolean descendingProminence = kind == Kind.PROMINENCE_FALLBACK;
            var origin = descendingProminence ? Kind.PROMINENCE_FORMATION : kind;
            int fallbackDelay = Kind.PROMINENCE_FORMATION.duration - 12;
            int occupied = origin == Kind.PROMINENCE_FORMATION ? fallbackDelay + Kind.PROMINENCE_FALLBACK.duration : kind.duration;
            long channel = hash(seed ^ (0x9e3779b97f4a7c15L * (origin.ordinal() + 1)));
            // Select a stable candidate first. Varying activity changes the envelope continuously.
            double clock = ticks + unit(channel) * origin.interval;
            long period = (long) Math.floor(clock / origin.interval);
            long random = hash(channel ^ period);
            float threshold = unit(random);
            float gate = smooth((chance - threshold) * 8);
            if (gate == 0) continue;
            double delay = unit(hash(random)) * (origin.interval - occupied);
            double age = clock - period * origin.interval - delay - (descendingProminence ? fallbackDelay : 0);
            var candidate = event(kind, hash(random + 3), age);
            if (candidate == null) continue;
            events[kind.ordinal()] = new Event(kind, candidate.x, candidate.y, candidate.z,
                    candidate.phase, candidate.strength * gate);
        }
        return events;
    }

    private static Event event(Kind kind, long seed, double age) {
        if (age <= 0 || age >= kind.duration) return null;
        float y = unit(hash(seed + 1)) * 1.72f - .86f;
        double angle = unit(hash(seed + 2)) * Math.TAU;
        float radius = (float) Math.sqrt(1 - y * y);
        float intensity = smooth((float) (age / kind.growth)) * smooth((float) ((kind.duration - age) / (kind.duration * .34)));
        return new Event(kind, (float) Math.cos(angle) * radius, y, (float) Math.sin(angle) * radius,
                (float) (age / kind.duration), intensity);
    }

    private static float smooth(float value) {
        float t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static long hash(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }

    private static float unit(long value) { return (value >>> 40) * 0x1.0p-24f; }
}
