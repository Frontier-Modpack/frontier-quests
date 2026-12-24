package dev.carb.frontierquests.trade;

import java.util.Comparator;
import java.util.List;

public final class Trades {
    private static volatile List<Trade> loaded = List.of();

    private Trades() {}

    public static List<Trade> all() {
        return loaded;
    }

    public static void set(List<Trade> trades) {
        loaded = trades.stream().sorted(Comparator.comparingInt(Trade::order).thenComparing(Trade::id)).toList();
    }
}
