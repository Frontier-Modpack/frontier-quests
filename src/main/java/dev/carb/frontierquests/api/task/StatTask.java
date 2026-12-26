package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.ValidationContext;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatType;

/**
 * A statistic of the player (those of the vanilla Statistics screen) goes up by {@code count}: by itself, counted from
 * when the task can be done, or with {@code "since_start": false} the player's whole total, also what came before.
 * As a {@code start} trigger it is always the total: nothing is counted for a quest nobody has yet.
 * <p>JSON fields: "stat" (an id of {@code minecraft:custom}, or {"type", "value"}), "count" (default 1), "since_start"
 * (default true).
 */
public record StatTask(StatId stat, long count, boolean sinceStart) implements TaskDef {
    /** A statistic by name: its type ({@code minecraft:mined}) and what it counts ({@code minecraft:stone}). */
    public record StatId(ResourceLocation type, ResourceLocation value) {
        private static final ResourceLocation CUSTOM = ResourceLocation.withDefaultNamespace("custom");
        private static final Codec<StatId> FULL = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("type", CUSTOM).forGetter(StatId::type),
                ResourceLocation.CODEC.fieldOf("value").forGetter(StatId::value)
        ).apply(i, StatId::new));
        /** The short form is the id of a custom statistic: {@code "minecraft:jump"}. */
        public static final Codec<StatId> CODEC = Codec.withAlternative(FULL, ResourceLocation.CODEC, id -> new StatId(CUSTOM, id));

        /** The game's statistic, or empty if this version (or the mods installed) has none by this name. */
        public Optional<Stat<?>> resolve() {
            return BuiltInRegistries.STAT_TYPE.getOptional(type).flatMap(t -> resolve(t, value));
        }

        private static <T> Optional<Stat<?>> resolve(StatType<T> type, ResourceLocation value) {
            return type.getRegistry().getOptional(value).map(type::get);
        }

        @Override
        public String toString() {
            return type.equals(CUSTOM) ? value.toString() : type + " " + value;
        }
    }

    public static final TaskType<StatTask> TYPE = new TaskType<>(FrontierQuests.id("stat"), RecordCodecBuilder.mapCodec(i -> i.group(
            StatId.CODEC.fieldOf("stat").forGetter(StatTask::stat),
            Codec.LONG.validate(n -> n > 0 ? DataResult.success(n)
                    : DataResult.error(() -> "The count of a statistic must be positive")).optionalFieldOf("count", 1L).forGetter(StatTask::count),
            Codec.BOOL.optionalFieldOf("since_start", true).forGetter(StatTask::sinceStart)
    ).apply(i, StatTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public long target() {
        return count;
    }

    /** Whether this is the statistic the task counts. */
    public boolean counts(Stat<?> awarded) {
        return stat.resolve().filter(own -> own == awarded).isPresent();
    }

    /** The player's whole total of it. */
    public long total(ServerPlayer player) {
        return stat.resolve().map(own -> player.getStats().getValue(own)).orElse(0);
    }

    @Override
    public void validate(ValidationContext ctx) {
        if (stat.resolve().isEmpty())
            ctx.warn("no such statistic: " + stat);
    }
}
