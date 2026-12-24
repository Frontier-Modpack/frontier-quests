package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.DefaultNamespace;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

public record SiteTask(String site, Optional<String> stage) implements TaskDef {
    public interface Source {
        long total(ResourceLocation site, String stage);

        long done(ResourceLocation site, String stage);

        default ResourceLocation finishedTrigger(ResourceLocation site, boolean stage) {
            return defaultTrigger(site, stage);
        }
    }

    private static ResourceLocation defaultTrigger(ResourceLocation site, boolean stage) {
        return ResourceLocation.fromNamespaceAndPath(site.getNamespace(), "site/" + site.getPath() + (stage ? "/stage_closed" : "/done"));
    }

    private static final Codec<String> STAGE = Codec.withAlternative(Codec.STRING, Codec.INT.xmap(String::valueOf, Integer::parseInt));

    public static final TaskType<SiteTask> TYPE = new TaskType<>(FrontierQuests.id("site"), RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.validate(s -> DefaultNamespace.tryParse(s) != null
                    ? DataResult.success(s) : DataResult.<String>error(() -> "Not a building site id: " + s)).fieldOf("site").forGetter(SiteTask::site),
            STAGE.optionalFieldOf("stage").forGetter(SiteTask::stage)
    ).apply(i, SiteTask::new)));

    private static volatile Source source;

    @org.jetbrains.annotations.ApiStatus.Internal
    public static void source(Source value) {
        source = value;
    }

    public ResourceLocation id() {
        return DefaultNamespace.parse(site);
    }

    @Override
    public long target() {
        Source s = source;
        return Math.max(1, s == null ? 0 : s.total(id(), stage.orElse(null)));
    }

    public long done() {
        Source s = source;
        return s == null ? 0 : Math.min(s.done(id(), stage.orElse(null)), target());
    }

    public ResourceLocation finishedTrigger() {
        Source s = source;
        return s == null ? defaultTrigger(id(), stage.isPresent()) : s.finishedTrigger(id(), stage.isPresent());
    }

    @Override
    public TaskType<?> type() {
        return TYPE;
    }
}
