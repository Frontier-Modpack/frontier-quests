package dev.carb.frontierquests.api.match;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.world.level.Level;

/**
 * Part of the world day a task can be limited to: {@code "time": "night"} or {@code "time": "day"}; a task
 * without it counts at any hour. The night is a fixed span of the day time (see the constants below); a mod with its own
 * idea of night should keep its numbers in step with these.
 */
public enum TimeOfDay {
    DAY("day"), NIGHT("night");

    /** Night in day ticks, 18:30 to 4:30 (see above). */
    public static final int NIGHT_START = 12500, NIGHT_END = 22500;
    private static final int TICKS_PER_DAY = 24000;

    public static final Codec<TimeOfDay> CODEC = Codec.STRING.comapFlatMap(s -> {
        for (TimeOfDay time : values())
            if (time.id.equals(s))
                return DataResult.success(time);
        return DataResult.error(() -> "time must be \"day\" or \"night\", not \"" + s + "\"");
    }, time -> time.id);

    private final String id;

    TimeOfDay(String id) {
        this.id = id;
    }

    /** Whether the world clock of this level is in that part of the day. */
    public boolean holds(Level level) {
        long t = level.getDayTime() % TICKS_PER_DAY;
        boolean night = t >= NIGHT_START && t < NIGHT_END;
        return night == (this == NIGHT);
    }
}
