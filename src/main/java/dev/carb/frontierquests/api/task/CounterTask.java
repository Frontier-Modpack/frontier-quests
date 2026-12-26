package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

/**
 * A counter written by code reaches {@code count}: a global one (the freight totals, one value for the whole
 * server) or, with {@code scope: "player"}, the counter of the player who does the quest (e.g. mail receipts).
 * Either way it is a state task: it counts what happened before the quest was accepted.
 * <p>JSON fields: "id" (counter id), "count" (positive), "scope" ("global" default, or "player").
 */
public record CounterTask(ResourceLocation id, long count, Scope scope) implements TaskDef {
    /** Whose counter the task reads. {@code "world"} is read as {@code "global"} (one value for the whole world). */
    public enum Scope implements StringRepresentable {
        GLOBAL("global"), PLAYER("player");

        private static final Codec<Scope> NAMES = StringRepresentable.fromEnum(Scope::values);
        public static final Codec<Scope> CODEC = Codec.withAlternative(NAMES,
                Codec.STRING.comapFlatMap(s -> "world".equals(s) ? DataResult.success(GLOBAL)
                        : DataResult.error(() -> "Unknown counter scope: " + s), Scope::getSerializedName));
        private final String id;

        Scope(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public static final TaskType<CounterTask> TYPE = new TaskType<>(FrontierQuests.id("counter"), RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(CounterTask::id),
            Codec.LONG.validate(n -> n > 0 ? DataResult.success(n)
                    : DataResult.error(() -> "A counter target must be positive")).fieldOf("count").forGetter(CounterTask::count),
            Scope.CODEC.optionalFieldOf("scope", Scope.GLOBAL).forGetter(CounterTask::scope)
    ).apply(i, CounterTask::new)));

    public CounterTask(ResourceLocation id, long count) {
        this(id, count, Scope.GLOBAL);
    }

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public long target() {
        return count;
    }
}
