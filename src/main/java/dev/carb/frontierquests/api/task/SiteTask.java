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

/**
 * Work on a building site (the mod that sets the {@link Source} keeps the sites: for example cells of a project laid
 * or taken down by hand over a ghost).
 * A state task, copied from {@link RestoreTask}: its progress is the number of cells done, its target the number of
 * cells, so the journal shows "n / total" and the HUD the count left. With a {@code stage} (the stage's id in the site's
 * file, or its number from 0) it counts that stage's cells: nothing before the stage opens, all of them once it is
 * closed. Without one it counts the whole work, every stage. Whoever does a cell, the site is the world's, the same for
 * all; a player who takes the quest later starts from the count now. The numbers come from the {@link Source} that
 * the content's mod sets; without one the target is 1 and nothing moves.
 * <p>JSON fields: "site" (site id), "stage" (stage id or number, optional).
 */
public record SiteTask(String site, Optional<String> stage) implements TaskDef {
    /** The sites, as the mod that owns them knows them. */
    public interface Source {
        /** The cells of the stage (all the stages if {@code stage} is null); 0 if there is no such site or stage. */
        long total(ResourceLocation site, String stage);

        /** How many of them are done. */
        long done(ResourceLocation site, String stage);

        /**
         * The trigger the source fires when a stage of the site closes ({@code stage} true) or the whole work is done:
         * what a {@code together} quest waits for. By default {@code <site namespace>:site/<site path>/stage_closed}
         * or {@code .../done}.
         */
        default ResourceLocation finishedTrigger(ResourceLocation site, boolean stage) {
            return defaultTrigger(site, stage);
        }
    }

    private static ResourceLocation defaultTrigger(ResourceLocation site, boolean stage) {
        return ResourceLocation.fromNamespaceAndPath(site.getNamespace(), "site/" + site.getPath() + (stage ? "/stage_closed" : "/done"));
    }

    /** A stage given as a number in the JSON is read as its text. */
    private static final Codec<String> STAGE = Codec.withAlternative(Codec.STRING, Codec.INT.xmap(String::valueOf, Integer::parseInt));

    public static final TaskType<SiteTask> TYPE = new TaskType<>(FrontierQuests.id("site"), RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.validate(s -> DefaultNamespace.tryParse(s) != null
                    ? DataResult.success(s) : DataResult.<String>error(() -> "Not a building site id: " + s)).fieldOf("site").forGetter(SiteTask::site),
            STAGE.optionalFieldOf("stage").forGetter(SiteTask::stage)
    ).apply(i, SiteTask::new)));

    private static volatile Source source;

    /** Sets the source; other mods call {@link dev.carb.frontierquests.api.FrontierQuestsApi} instead. */
    @org.jetbrains.annotations.ApiStatus.Internal
    public static void source(Source value) {
        source = value;
    }

    /** The site's id; one without a namespace takes the {@link DefaultNamespace}. */
    public ResourceLocation id() {
        return DefaultNamespace.parse(site);
    }

    /** The cells of the stage or of the whole work (at least 1: a site not defined yet is a task that cannot be done). */
    @Override
    public long target() {
        Source s = source;
        return Math.max(1, s == null ? 0 : s.total(id(), stage.orElse(null)));
    }

    /** The cells done now. */
    public long done() {
        Source s = source;
        return s == null ? 0 : Math.min(s.done(id(), stage.orElse(null)), target());
    }

    /**
     * The trigger the {@link Source} fires when the stage closes (the stage's task) or the work is done (the whole work's):
     * what a {@code together} quest waits for.
     */
    public ResourceLocation finishedTrigger() {
        Source s = source;
        return s == null ? defaultTrigger(id(), stage.isPresent()) : s.finishedTrigger(id(), stage.isPresent());
    }

    @Override
    public TaskType<?> type() {
        return TYPE;
    }
}
