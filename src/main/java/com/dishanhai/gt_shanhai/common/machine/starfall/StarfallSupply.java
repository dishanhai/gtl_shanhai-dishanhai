package com.dishanhai.gt_shanhai.common.machine.starfall;

/** One server tick. The launch charge is present only on the first paid tick. */
record StarfallSupply(int darkMatter, int spacetime, int plasma, long eu, long cwu) {
    static final int OK = 0, STRUCTURE = 1, DARK_MATTER = 2, SPACETIME = 3, PLASMA = 4,
            ENERGY = 5, COMPUTATION = 6, ERROR = 7;

    interface Ports {
        boolean current();
        long take(int resource, long amount, boolean simulate);
        long availableCwu();
        Reservation reserve(long cwu);
        Runnable checkpoint(StarfallSupply cost);
        void publish(StarfallSupply cost);
    }

    interface Reservation extends AutoCloseable {
        void commit();
        @Override void close();
    }

    int pay(Ports ports, boolean simulate) {
        if (darkMatter < 0 || spacetime < 0 || plasma < 0 || eu < 0 || cwu < 0) return ERROR;
        if (!ports.current()) return STRUCTURE;
        int quote = transfer(ports, true);
        if (quote != OK) return quote;
        if (simulate) return cwu > 0 && ports.availableCwu() < cwu ? COMPUTATION : OK;

        // Reserving CWU can fail after a quote. No local inventory has been changed yet.
        try (var reserved = cwu == 0 ? null : ports.reserve(cwu)) {
            if (cwu > 0 && reserved == null) return COMPUTATION;
            if (!ports.current()) return STRUCTURE;
            var undo = ports.checkpoint(this);
            boolean committed = false;
            try {
                int debit = transfer(ports, false);
                if (debit != OK) return debit;
                if (!ports.current()) return STRUCTURE;
                if (reserved != null) reserved.commit();
                committed = true;
            } finally {
                if (!committed) undo.run();
            }
        }
        ports.publish(this);
        return OK;
    }

    private int transfer(Ports ports, boolean simulate) {
        if (darkMatter > 0 && ports.take(DARK_MATTER, darkMatter, simulate) != darkMatter) return DARK_MATTER;
        if (spacetime > 0 && ports.take(SPACETIME, spacetime, simulate) != spacetime) return SPACETIME;
        if (plasma > 0 && ports.take(PLASMA, plasma, simulate) != plasma) return PLASMA;
        if (eu > 0 && ports.take(ENERGY, eu, simulate) != eu) return ENERGY;
        return OK;
    }
}
