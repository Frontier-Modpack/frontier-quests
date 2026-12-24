package dev.carb.frontierquests.api.match;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;

public final class WeekTime {
    public static final List<String> WEEKDAYS =
            List.of("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday");
    private static final long TICKS_PER_DAY = 24000;

    private WeekTime() {}

    public static final Codec<String> DAY = Codec.STRING.comapFlatMap(s -> WEEKDAYS.contains(s)
            ? DataResult.success(s)
            : DataResult.error(() -> "days must be weekday ids (\"monday\"..\"sunday\"), not \"" + s + "\""), s -> s);

    public static final Codec<Integer> CLOCK = Codec.STRING.comapFlatMap(WeekTime::parseClock,
            m -> m / 60 + ":" + String.format("%02d", m % 60));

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

    public static String weekday(long dayTime) {
        return WEEKDAYS.get((int) Math.floorMod(Math.floorDiv(dayTime, TICKS_PER_DAY), 7L));
    }

    public static int minuteOfDay(long dayTime) {
        return (int) (Math.floorMod(dayTime + 6000, TICKS_PER_DAY) * 60 / 1000);
    }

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
        }
        return DataResult.error(() -> "hours must be clock times like \"8:00\", not \"" + s + "\"");
    }
}
