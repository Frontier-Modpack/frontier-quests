package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.TownChangeState;
import dev.carb.frontierquests.api.match.Area;
import dev.carb.frontierquests.api.match.TimeOfDay;
import dev.carb.frontierquests.api.match.WeekTime;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Get within {@code radius} blocks (per axis) of a position; with {@code "time": "night"} (or {@code "day"}) only
 * while the world clock is in that part of the day; with {@code "after_town_change": "<id>"} only once that change
 * of the world stands ({@link TownChangeState}): a visit to stones that are not set yet does not count. With
 * {@code "days": ["sunday"]} and {@code "hours": {"from": "8:00", "to": "12:00"}} only on those weekdays and in
 * those hours. With
 * {@code "everyone": true} it counts only while every player online stands in the area and has reached this task.
 * The {@code "fires"} written on it (a reward trigger run the moment it is done, for a scene on the
 * spot) is a field of every task ({@link dev.carb.frontierquests.api.quest.Task#fires}).
 * <p>JSON fields: "pos" [x,y,z], "radius", "dimension", "time", "after_town_change", "everyone", "days", "hours".
 */
public record LocationTask(BlockPos pos, int radius, ResourceKey<Level> dimension, Optional<TimeOfDay> time,
                           Optional<ResourceLocation> afterTownChange, boolean everyone, List<String> days,
                           Optional<WeekTime.Hours> hours) implements TaskDef {
    public static final TaskType<LocationTask> TYPE = new TaskType<>(FrontierQuests.id("location"), RecordCodecBuilder.mapCodec(i -> i.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(LocationTask::pos),
            Codec.intRange(0, 512).optionalFieldOf("radius", 3).forGetter(LocationTask::radius),
            Level.RESOURCE_KEY_CODEC.optionalFieldOf("dimension", Level.OVERWORLD).forGetter(LocationTask::dimension),
            TimeOfDay.CODEC.optionalFieldOf("time").forGetter(LocationTask::time),
            ResourceLocation.CODEC.optionalFieldOf("after_town_change").forGetter(LocationTask::afterTownChange),
            Codec.BOOL.optionalFieldOf("everyone", false).forGetter(LocationTask::everyone),
            WeekTime.DAY.listOf().optionalFieldOf("days", List.of()).forGetter(LocationTask::days),
            WeekTime.Hours.CODEC.optionalFieldOf("hours").forGetter(LocationTask::hours)
    ).apply(i, LocationTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public boolean aboutPlace() {
        return true;
    }

    public Area area() {
        return Area.around(pos, radius);
    }

    public LocationTask(BlockPos pos, int radius, ResourceKey<Level> dimension, Optional<TimeOfDay> time) {
        this(pos, radius, dimension, time, Optional.empty(), false, List.of(), Optional.empty());
    }

    /** Whether the hour and the weekday of this level allow the task (always, without {@code time}, {@code days}, {@code hours}). */
    public boolean timeAllows(Level level) {
        return time.map(t -> t.holds(level)).orElse(true) && WeekTime.holds(days, hours, level.getDayTime());
    }

    /** Whether the task counts for this player now: the hour, and the change of the world it waits for. */
    public boolean allows(ServerPlayer player) {
        return timeAllows(player.level())
                && afterTownChange.map(id -> TownChangeState.applied(player.server, id)).orElse(true);
    }
}
