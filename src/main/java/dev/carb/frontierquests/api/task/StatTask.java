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

public record StatTask(StatId stat, long count, boolean sinceStart) implements TaskDef {
    public record StatId(ResourceLocation type, ResourceLocation value) {
        private static final ResourceLocation CUSTOM = ResourceLocation.withDefaultNamespace("custom");
        private static final Codec<StatId> FULL = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("type", CUSTOM).forGetter(StatId::type),
                ResourceLocation.CODEC.fieldOf("value").forGetter(StatId::value)
        ).apply(i, StatId::new));
        public static final Codec<StatId> CODEC = Codec.withAlternative(FULL, ResourceLocation.CODEC, id -> new StatId(CUSTOM, id));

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

    public boolean counts(Stat<?> awarded) {
        return stat.resolve().filter(own -> own == awarded).isPresent();
    }

    public long total(ServerPlayer player) {
        return stat.resolve().map(own -> player.getStats().getValue(own)).orElse(0);
    }

    @Override
    public void validate(ValidationContext ctx) {
        if (stat.resolve().isEmpty())
            ctx.warn("no such statistic: " + stat);
    }
}
