package dev.carb.frontierquests.quest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.StartTrigger;
import dev.carb.frontierquests.api.quest.Task;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.task.AdvancementTask;
import dev.carb.frontierquests.api.task.BiomeTask;
import dev.carb.frontierquests.api.task.DimensionTask;
import dev.carb.frontierquests.api.task.StructureTask;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * The names in the quests that only a running world can check: biomes, structures, dimensions and advancements come from
 * datapacks too, and may be read after the quests. Logged once the server has started and after each {@code /reload},
 * and part of {@code /fq validate}. Warnings: the thing may belong to a mod that is not installed.
 */
public final class WorldChecks {
    private WorldChecks() {}

    public static void register(IEventBus bus) {
        bus.addListener(ServerStartedEvent.class, e -> log(e.getServer()));
        bus.addListener(OnDatapackSyncEvent.class, e -> {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (e.getPlayer() == null && server != null)    // a /reload, not a player joining
                log(server);
        });
    }

    private static void log(MinecraftServer server) {
        for (ValidationIssue issue : issues(server, Quests.book().quests()))
            FrontierQuests.LOGGER.warn("Quest warning: {}", issue);
    }

    /** What these quests name and this world does not have. */
    public static List<ValidationIssue> issues(MinecraftServer server, Collection<Quest> quests) {
        List<ValidationIssue> out = new ArrayList<>();
        for (Quest quest : quests) {
            Stream.concat(quest.tasks().stream().map(Task::def), quest.start().stream().map(StartTrigger::def))
                    .forEach(def -> missing(server, def).ifPresent(what -> out.add(ValidationIssue.warn(quest.id(), what))));
            // with no mod that has NPCs, a giver that is not the journal's is a typo (the loader checks the rest)
            quest.giver().filter(giver -> Givers.knownPredicate() == null && !Givers.isKnown(giver)).ifPresent(giver ->
                    out.add(ValidationIssue.warn(quest.id(), "unknown giver '" + giver + "': no mod registered it and there is no file "
                            + GiverLoader.DIRECTORY + "/" + giver + ".json")));
        }
        return out;
    }

    private static Optional<String> missing(MinecraftServer server, TaskDef def) {
        if (def instanceof BiomeTask biome)
            return biome.dimension().flatMap(dimension -> missing(server, dimension))
                    .or(() -> missing(server, Registries.BIOME, biome.biome(), "biome"));
        if (def instanceof StructureTask structure)
            return missing(server, Registries.STRUCTURE, structure.structure(), "structure");
        if (def instanceof DimensionTask dimension)
            return missing(server, dimension.dimension());
        if (def instanceof AdvancementTask advancement && server.getAdvancements().get(advancement.advancement()) == null)
            return Optional.of("unknown advancement '" + advancement.advancement() + "'");
        return Optional.empty();
    }

    private static Optional<String> missing(MinecraftServer server, ResourceKey<Level> dimension) {
        return server.getLevel(dimension) != null ? Optional.empty() : Optional.of("unknown dimension '" + dimension.location() + "'");
    }

    private static <T> Optional<String> missing(MinecraftServer server, ResourceKey<Registry<T>> key, RegistryMatcher<T> matcher,
                                                String what) {
        Registry<T> registry = server.registryAccess().registryOrThrow(key);
        boolean there = matcher.isTag() ? registry.getTag(matcher.tag()).isPresent() : registry.containsKey(matcher.id());
        return there ? Optional.empty() : Optional.of("unknown " + what + " '" + matcher + "'");
    }
}
