package dev.carb.frontierquests.progress;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which offers a giver shows in front and which wait behind them:
 * <ul>
 *   <li>what is not a new offer (repeatables, quests tied to an event, quests the player took before) is always in front,
 *       and so is a {@code together} quest somebody else already took;</li>
 *   <li>a new offer of a line the player has a quest under way in with this giver is held: neither in front nor behind;</li>
 *   <li>quests that exclude each other, offered together by the giver, are in front together as a choice, outside the
 *       limit of their place;</li>
 *   <li>of the other new offers, one per place ({@link dev.carb.frontierquests.api.OfferSlots}, the colour of the mark)
 *       is in front: one that has waited more than {@link #STALE_DAYS} days before one that has not (point 2 of the same
 *       decision), and among those of the same kind the freshest, the one unlocked last; on the same day the giver's own
 *       line, then the book's order. An urgent one ({@link Rules#urgent}: the works of a mine whose claim is registered)
 *       goes before them all;</li>
 *   <li>the rest wait, in the same order, for «Anything else?» in the talk and the greyed titles in the journal.</li>
 * </ul>
 * Pure: the caller says how to read an offer ({@link Rules}) and gives the offers in the book's order and today's day.
 */
public final class OfferLimit {
    private OfferLimit() {}

    /**
     * An offer that has waited longer than this, in game days since it was unlocked, goes in front of the fresher ones of
     * its place.
     */
    public static final long STALE_DAYS = 7;

    /** How the rule reads one offer. */
    public interface Rules<T> {
        /** Whether it counts in the limit (one the player never took, not a repeatable, an event...). */
        boolean isNew(T offer);

        /** A new offer that is always in front all the same: a {@code together} quest another player already took. */
        boolean alwaysShown(T offer);

        /** Whether its line has a quest under way with this giver: it waits for that to be done. */
        boolean held(T offer);

        /**
         * Whether it is one of a choice: a quest that excludes another (or is excluded by one) that this giver also has
         * as a new offer, not held. The quests of a choice are in front together, outside the limit of their place.
         */
        boolean choice(T offer);

        /** Whether it goes before every other of its place, however long they have waited. */
        default boolean urgent(T offer) {
            return false;
        }

        /** Its place: one new offer in front per place. */
        int slot(T offer);

        /**
         * The game day it was unlocked, -1 if it never had to be (no requirement, or none that keeps a day): it then
         * counts as waiting since day 0, as {@code offeredSince} says.
         */
        long unlockDay(T offer);

        /** Whether its line is the giver's own (the line in which this giver hands out the most quests). */
        boolean homeLine(T offer);
    }

    /**
     * What a giver shows: {@code shown} in the order of the offers (the same list when nothing is held or waits), and
     * {@code waiting} in the order they would come forward (the stale ones first, then from the freshest down). A held
     * offer is in neither.
     */
    public record Split<T>(List<T> shown, List<T> waiting) {}

    /** One new offer with what orders it, read once; {@code urgent} as {@link Rules#urgent}, {@code stale} when it has waited more than {@link #STALE_DAYS}. */
    private record Candidate<T>(T offer, int index, boolean urgent, long day, boolean stale, boolean home) {}

    /**
     * The urgent one first; then the one that has waited too long; then, among the stale ones as among the
     * others, the fresher; on the same
     * day the giver's own line; then the book's order.
     */
    private static final Comparator<Candidate<?>> ORDER = Comparator
            .comparing((Candidate<?> c) -> !c.urgent())
            .thenComparing(c -> !c.stale())
            .thenComparingLong(c -> -c.day())
            .thenComparing(c -> !c.home())
            .thenComparingInt(Candidate::index);

    /** Whether an offer unlocked on {@code day} (-1: from the start, day 0) has waited more than {@link #STALE_DAYS} by {@code today}. */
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
