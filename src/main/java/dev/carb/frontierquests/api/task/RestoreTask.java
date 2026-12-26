package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.DefaultNamespace;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import net.minecraft.resources.ResourceLocation;

/**
 * Mend every ruined piece of a restoration group (the mod that sets the {@link Source} keeps the groups of ruined
 * blocks). A state task:
 * its progress is the number of pieces mended, its target the number of pieces of the group, so the journal and the HUD
 * show how many are left, like any task with a count. Whoever mends a piece, the world is the same for all.
 * The group's total comes from the {@link Source} that the content's mod sets; without one the target is 1 and nothing moves.
 * <p>JSON fields: "group" (restoration group id).
 */
public record RestoreTask(String group) implements TaskDef {
    /** The restoration groups, as the mod that owns them knows them. */
    public interface Source {
        /** How many pieces the group has; 0 if there is no such group. */
        int total(String group);

        /** How many of them are already mended. */
        int mended(String group);

        /**
         * The trigger the source fires when the group is finished: what a {@code together} quest waits for. By default
         * {@code <default namespace>:restored/<group>} (see {@link DefaultNamespace}).
         */
        default ResourceLocation finishedTrigger(String group) {
            return defaultTrigger(group);
        }
    }

    private static ResourceLocation defaultTrigger(String group) {
        return ResourceLocation.fromNamespaceAndPath(DefaultNamespace.get(), "restored/" + group);
    }

    public static final TaskType<RestoreTask> TYPE = new TaskType<>(FrontierQuests.id("restore"), RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.validate(g -> valid(g) ? DataResult.success(g)
                    : DataResult.error(() -> "A restoration group id uses only a-z, 0-9 and _: " + g)).fieldOf("group").forGetter(RestoreTask::group)
    ).apply(i, RestoreTask::new)));

    private static volatile Source source;

    /** Sets the source; other mods call {@link dev.carb.frontierquests.api.FrontierQuestsApi} instead. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public static void source(Source value) {
        source = value;
    }

    private static boolean valid(String id) {
        return !id.isEmpty() && id.chars().allMatch(c -> c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_');
    }

    /** The pieces of the group (at least 1: a group not defined yet is a task that cannot be done). */
    @Override
    public long target() {
        Source s = source;
        return Math.max(1, s == null ? 0 : s.total(group));
    }

    /** The pieces mended now. */
    public long mended() {
        Source s = source;
        return s == null ? 0 : Math.min(s.mended(group), target());
    }

    /** The trigger the {@link Source} fires when the group is finished: what a {@code together} quest waits for. */
    public ResourceLocation finishedTrigger() {
        Source s = source;
        return s == null ? defaultTrigger(group) : s.finishedTrigger(group);
    }

    @Override
    public TaskType<?> type() {
        return TYPE;
    }
}
