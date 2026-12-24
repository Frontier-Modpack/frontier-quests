package dev.carb.frontierquests.progress;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class OfferLimit {
    private OfferLimit() {}

    public static final long STALE_DAYS = 7;

    public interface Rules<T> {
        boolean isNew(T offer);

        boolean alwaysShown(T offer);

        boolean held(T offer);

        boolean choice(T offer);

        default boolean urgent(T offer) {
            return false;
        }

        int slot(T offer);

        long unlockDay(T offer);

        boolean homeLine(T offer);
    }

    public record Split<T>(List<T> shown, List<T> waiting) {}

    private record Candidate<T>(T offer, int index, boolean urgent, long day, boolean stale, boolean home) {}

    private static final Comparator<Candidate<?>> ORDER = Comparator
            .comparing((Candidate<?> c) -> !c.urgent())
            .thenComparing(c -> !c.stale())
            .thenComparingLong(c -> -c.day())
            .thenComparing(c -> !c.home())
            .thenComparingInt(Candidate::index);

    public static boolean stale(long day, long today) {
        return today - Math.max(0, day) > STALE_DAYS;
    }

    public static <T> Split<T> split(List<T> offered, Rules<T> rules, long today) {
        boolean[] front = new boolean[offered.size()];
        Map<Integer, Candidate<T>> best = new HashMap<>();
        List<Candidate<T>> waiting = new ArrayList<>();
        boolean held = false;
        for (int i = 0; i < offered.size(); i++) {
            T offer = offered.get(i);
            if (!rules.isNew(offer) || rules.alwaysShown(offer)) {
                front[i] = true;
                continue;
            }
            if (rules.held(offer)) {
                held = true;
                continue;
            }
            if (rules.choice(offer)) {
                front[i] = true;
                continue;
            }
            int slot = rules.slot(offer);
            long day = rules.unlockDay(offer);
            Candidate<T> candidate = new Candidate<>(offer, i, rules.urgent(offer), day, stale(day, today), rules.homeLine(offer));
            Candidate<T> other = best.putIfAbsent(slot, candidate);
            if (other == null)
                continue;
            if (ORDER.compare(candidate, other) < 0) {
                best.put(slot, candidate);
                waiting.add(other);
            } else {
                waiting.add(candidate);
            }
        }
        if (!held && waiting.isEmpty())
            return new Split<>(offered, List.of());
        for (Candidate<T> candidate : best.values())
            front[candidate.index()] = true;
        List<T> shown = new ArrayList<>();
        for (int i = 0; i < offered.size(); i++)
            if (front[i])
                shown.add(offered.get(i));
        waiting.sort(ORDER);
        List<T> behind = new ArrayList<>(waiting.size());
        for (Candidate<T> candidate : waiting)
            behind.add(candidate.offer());
        return new Split<>(shown, behind);
    }
}
