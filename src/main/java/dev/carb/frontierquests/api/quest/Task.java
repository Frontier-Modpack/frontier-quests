package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.DeliveryTask;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.match.ItemSpec;
import dev.carb.frontierquests.api.task.DeliverTask;
import dev.carb.frontierquests.api.task.ItemTask;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * One task of a quest: its definition, an optional custom {@code title} replacing the automatic description and an
 * optional {@code hud}, the very short line the pinned list shows while this is the task to do, and an optional
 * {@code gives}: the item the player receives when this task is completed, and an optional {@code fires}: a reward trigger
 * run when it is completed, once per run like {@code gives}.
 * <p>
 * {@code pooledSetting} and {@code perColonistSetting} are the {@code pooled} and {@code per_colonist} fields as written;
 * {@link #pooled()} and {@link #perColonist()} are what the quest uses, resolved by {@link #inQuest} when the quest is
 * built. In a {@code together} quest, also one that repeats, every
 * task that consumes items (a {@code deliver}, or an {@code item} task of a quest with {@code deliver}) is pooled
 * unless it says {@code "pooled": false}, and a pooled task
 * of more than one item asks {@link #DEFAULT_PER_COLONIST} more per extra colonist unless it writes its own
 * {@code per_colonist}; a single item (a letter, a key, a found book) stays one, since the story has only one
 * {@code secret}: the task is about something the player has to find (a map, a hidden thing), so the pinned list and the
 * journal show its {@code hud} or {@code title}, never the item's icon or name, which would give the find away.
 * {@code icon} (an item id): the icon the journal shows for a task that is about no item of its own ({@code trigger},
 * {@code counter}, {@code site}, {@code restore}, tasks of other mods), with that item's tooltip on hover..
 */
public record Task(TaskDef def, Optional<String> title, Optional<String> hud, Optional<Gives> gives,
                   Optional<ResourceLocation> fires, Optional<Boolean> pooledSetting, Optional<Double> perColonistSetting, boolean pooled, double perColonist,
                   boolean secret, Optional<ItemSpec> icon) {
    /** Half the base count again for each colonist after the first: 16 alone, 24 in two, 32 in three. */
    public static final double DEFAULT_PER_COLONIST = 0.5;

    public static final Codec<Task> CODEC = RecordCodecBuilder.create(i -> i.group(
            TaskDef.MAP_CODEC.forGetter(Task::def),
            Codec.STRING.optionalFieldOf("title").forGetter(Task::title),
            Codec.STRING.optionalFieldOf("hud").forGetter(Task::hud),
            Gives.CODEC.optionalFieldOf("gives").forGetter(Task::gives),
            ResourceLocation.CODEC.optionalFieldOf("fires").forGetter(Task::fires),
            Codec.BOOL.optionalFieldOf("pooled").forGetter(Task::pooledSetting),
            Codec.DOUBLE.validate(value -> Double.isFinite(value) && value >= 0
                    ? DataResult.success(value)
                    : DataResult.error(() -> "per_colonist must be finite and nonnegative")).optionalFieldOf("per_colonist").forGetter(Task::perColonistSetting),
            Codec.BOOL.optionalFieldOf("secret", false).forGetter(Task::secret),
            ItemSpec.CODEC.optionalFieldOf("icon").forGetter(Task::icon)
    ).apply(i, Task::new));

    /** The task as written, not yet resolved against its quest. */
    public Task(TaskDef def, Optional<String> title, Optional<String> hud, Optional<Gives> gives, Optional<ResourceLocation> fires,
                Optional<Boolean> pooledSetting, Optional<Double> perColonistSetting, boolean secret, Optional<ItemSpec> icon) {
        this(def, title, hud, gives, fires, pooledSetting, perColonistSetting, pooledSetting.orElse(false), perColonistSetting.orElse(0D), secret, icon);
    }

    public Task(TaskDef def, Optional<String> title, Optional<String> hud, Optional<Gives> gives) {
        this(def, title, hud, gives, Optional.empty(), Optional.empty(), Optional.empty(), false, Optional.empty());
    }

    public Task(TaskDef def, Optional<String> title, Optional<String> hud) {
        this(def, title, hud, Optional.empty());
    }

    public Task(TaskDef def, Optional<String> title) {
        this(def, title, Optional.empty());
    }

    public Task(TaskDef def) {
        this(def, Optional.empty());
    }

    /**
     * This task with {@link #pooled()} and {@link #perColonist()} resolved for its quest. An explicit {@code pooled}
     * stays as written (the validator reports one that does not fit); the default pools only what can be pooled.
     */
    Task inQuest(boolean together, Optional<DeliverSpec> deliver) {
        boolean resolved = pooledSetting.orElseGet(() -> together && consumesItems(deliver));
        double scale = perColonistSetting.orElse(resolved && def.target() > 1 ? DEFAULT_PER_COLONIST : 0D);
        return resolved == pooled && scale == perColonist ? this
                : new Task(def, title, hud, gives, fires, pooledSetting, perColonistSetting, resolved, scale, secret, icon);
    }

    /** Whether the task takes items from the player: a {@code deliver}, or an {@code item} task of a delivery quest. */
    private boolean consumesItems(Optional<DeliverSpec> deliver) {
        if (!(def instanceof DeliverTask || def instanceof ItemTask && deliver.isPresent()))
            return false;
        Optional<Boolean> own = def instanceof DeliveryTask d ? d.consume() : ((ItemTask) def).consume();
        return own.orElseGet(() -> deliver.map(DeliverSpec::consume).orElse(true));
    }
}
