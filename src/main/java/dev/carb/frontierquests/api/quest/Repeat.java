package dev.carb.frontierquests.api.quest;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.util.StringRepresentable;

/**
 * Makes a quest repeatable: {@code reset: "daily"} (offered again every game day, like the contracts),
 * {@code cooldown} (after completion: {@code "3d"} game days, {@code "6h"} game hours, or a number of
 * ticks), and {@code max} (completions allowed; none = unlimited). An empty object repeats without end.
 */
public record Repeat(Optional<Reset> reset, Optional<Long> cooldownTicks, Optional<Integer> max) {
    public static final long TICKS_PER_DAY = 24000;
    public static final long TICKS_PER_HOUR = 1000;

    public enum Reset implements StringRepresentable {
        DAILY("daily");

        public static final Codec<Reset> CODEC = StringRepresentable.fromEnum(Reset::values);
        private final String id;

        Reset(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    /** {@code 3d}, {@code 6h} or a plain number of ticks (a JSON number or a string of digits). */
    static final Codec<Long> COOLDOWN = Codec.either(Codec.LONG, Codec.STRING).comapFlatMap(
            e -> e.map(ticks -> positive(ticks), Repeat::parseDuration),
            ticks -> ticks % TICKS_PER_DAY == 0 ? Either.right(ticks / TICKS_PER_DAY + "d")
                    : ticks % TICKS_PER_HOUR == 0 ? Either.right(ticks / TICKS_PER_HOUR + "h") : Either.left(ticks));

    public static final Codec<Repeat> CODEC = RecordCodecBuilder.create(i -> i.group(
            Reset.CODEC.optionalFieldOf("reset").forGetter(Repeat::reset),
            COOLDOWN.optionalFieldOf("cooldown").forGetter(Repeat::cooldownTicks),
            Codecs.COUNT.optionalFieldOf("max").forGetter(Repeat::max)
    ).apply(i, Repeat::new));

    private static DataResult<Long> positive(long ticks) {
        return ticks > 0 ? DataResult.success(ticks) : DataResult.error(() -> "A cooldown must be positive");
    }

    private static DataResult<Long> parseDuration(String s) {
        try {
            if (s.endsWith("d"))
                return positive(Long.parseLong(s.substring(0, s.length() - 1)) * TICKS_PER_DAY);
            if (s.endsWith("h"))
                return positive(Long.parseLong(s.substring(0, s.length() - 1)) * TICKS_PER_HOUR);
            return positive(Long.parseLong(s));
        } catch (NumberFormatException e) {
            return DataResult.error(() -> "Not a duration (use 3d, 6h or ticks): '" + s + "'");
        }
    }

    public boolean daily() {
        return reset.isPresent();
    }
}
