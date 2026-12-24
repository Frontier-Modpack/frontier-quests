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

public record Task(TaskDef def, Optional<String> title, Optional<String> hud, Optional<Gives> gives,
                   Optional<ResourceLocation> fires, Optional<Boolean> pooledSetting, Optional<Double> perColonistSetting, boolean pooled, double perColonist,
                   boolean secret, Optional<ItemSpec> icon) {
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

    Task inQuest(boolean together, Optional<DeliverSpec> deliver) {
        boolean resolved = pooledSetting.orElseGet(() -> together && consumesItems(deliver));
        double scale = perColonistSetting.orElse(resolved && def.target() > 1 ? DEFAULT_PER_COLONIST : 0D);
        return resolved == pooled && scale == perColonist ? this
                : new Task(def, title, hud, gives, fires, pooledSetting, perColonistSetting, resolved, scale, secret, icon);
    }

    private boolean consumesItems(Optional<DeliverSpec> deliver) {
        if (!(def instanceof DeliverTask || def instanceof ItemTask && deliver.isPresent()))
            return false;
        Optional<Boolean> own = def instanceof DeliveryTask d ? d.consume() : ((ItemTask) def).consume();
        return own.orElseGet(() -> deliver.map(DeliverSpec::consume).orElse(true));
    }
}
