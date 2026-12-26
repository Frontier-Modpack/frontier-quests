package dev.carb.frontierquests.trade;

import java.util.Comparator;
import java.util.List;

/** The loaded trades, in the order of the journal: one volatile list, swapped whole on every reload. */
public final class Trades {
    private static volatile List<Trade> loaded = List.of();

    private Trades() {}

    public static List<Trade> all() {
        return loaded;
    }

    /** Swaps the trades (the loader, and the game tests that need trades of their own). */
    public static void set(List<Trade> trades) {
        loaded = trades.stream().sorted(Comparator.comparingInt(Trade::order).thenComparing(Trade::id)).toList();
    }
}
