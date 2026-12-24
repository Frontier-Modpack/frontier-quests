package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.DefaultNamespace;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import net.minecraft.resources.ResourceLocation;

public record RestoreTask(String group) implements TaskDef {
    public interface Source {
        int total(String group);

        int mended(String group);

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

    @org.jetbrains.annotations.ApiStatus.Internal
    public static void source(Source value) {
        source = value;
    }

    private static boolean valid(String id) {
        return !id.isEmpty() && id.chars().allMatch(c -> c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_');
    }

    @Override
    public long target() {
        Source s = source;
        return Math.max(1, s == null ? 0 : s.total(group));
    }

    public long mended() {
        Source s = source;
        return s == null ? 0 : Math.min(s.mended(group), target());
    }

    public ResourceLocation finishedTrigger() {
        Source s = source;
        return s == null ? defaultTrigger(group) : s.finishedTrigger(group);
    }

    @Override
    public TaskType<?> type() {
        return TYPE;
    }
}
