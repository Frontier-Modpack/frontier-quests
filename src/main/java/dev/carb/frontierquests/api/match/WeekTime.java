package dev.carb.frontierquests.api.match;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;

/**
 * Days of the week and hours of the day a task can be limited to: {@code "days": ["sunday"]} and
 * {@code "hours": {"from": "8:00", "to": "12:00"}}; either can be left out. Pure arithmetic on the world's day time, no
 * saved data and no tick: day time 0 is 6:00 (vanilla), and day 0 of the world is a Monday, as in Frontier's calendar
 * ({@code TownCalendar}, the outings' {@code weekdays}); a mod with another calendar should keep in step with this.
 * The hours are a half-open span, from included and to excluded; a span with from after to runs past midnight.
 */
public final class WeekTime {
    public static final List<String> WEEKDAYS =
            List.of("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday");
    private static final long TICKS_PER_DAY = 24000;

    private WeekTime() {}

    /** A weekday by its id, "monday".."sunday". */
    public static final Codec<String> DAY = Codec.STRING.comapFlatMap(s -> WEEKDAYS.contains(s)
            ? DataResult.success(s)
            : DataResult.error(() -> "days must be weekday ids (\"monday\"..\"sunday\"), not \"" + s + "\""), s -> s);

    /** A clock time "H:MM", as minutes since midnight. */
    public static final Codec<Integer> CLOCK = Codec.STRING.comapFlatMap(WeekTime::parseClock,
            m -> m / 60 + ":" + String.format("%02d", m % 60));

    /** From and to, in minutes since midnight. */
    public record Hours(int from, int to) {
        public static final Codec<Hours> CODEC = RecordCodecBuilder.<Hours>create(i -> i.group(
                CLOCK.fieldOf("from").forGetter(Hours::from),
                CLOCK.fieldOf("to").forGetter(Hours::to)
        ).apply(i, Hours::new)).validate(h -> h.from == h.to
                ? DataResult.error(() -> "hours: from and to are the same") : DataResult.success(h));

        public boolean holds(int minute) {
            return from < to ? minute >= from && minute < to : minute >= from || minute < to;
        }
    }

    /** The weekday id of a day time. */
    public static String weekday(long dayTime) {
        return WEEKDAYS.get((int) Math.floorMod(Math.floorDiv(dayTime, TICKS_PER_DAY), 7L));
    }

    /** Minutes since midnight of a day time, 0..1439. */
    public static int minuteOfDay(long dayTime) {
        return (int) (Math.floorMod(dayTime + 6000, TICKS_PER_DAY) * 60 / 1000);
    }

    /**
     * Whether a day time is on one of the days (any day when empty) and inside the hours (any hour when absent). The
     * day is the calendar day at that moment, also for a span past midnight.
     */
    public static boolean holds(List<String> days, Optional<Hours> hours, long dayTime) {
        return (days.isEmpty() || days.contains(weekday(dayTime)))
                && hours.map(h -> h.holds(minuteOfDay(dayTime))).orElse(true);
    }

    private static DataResult<Integer> parseClock(String s) {
        int colon = s.indexOf(':');
        try {
            int h = Integer.parseInt(colon < 0 ? s : s.substring(0, colon));
            int m = colon < 0 ? 0 : Integer.parseInt(s.substring(colon + 1));
            if (h >= 0 && h <= 24 && m >= 0 && m < 60 && h * 60 + m <= 1440)
                return DataResult.success(h * 60 + m == 1440 ? 0 : h * 60 + m);
        } catch (NumberFormatException ignored) {
            // falls through to the error
        }
        return DataResult.error(() -> "hours must be clock times like \"8:00\", not \"" + s + "\"");
    }
}
