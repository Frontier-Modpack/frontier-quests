package dev.carb.frontierquests.story;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.QuestValidator;
import dev.carb.frontierquests.quest.Quests;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * Reads the story, {@code data/<ns>/frontier_story/story.json}, on every data reload (registered after the
 * {@link dev.carb.frontierquests.quest.QuestLoader}). Only a file named {@code story} is the story; other files of the
 * folder are ignored (the game tests keep theirs there). The chapters are worked out from the quests the first time
 * the book is asked ({@link QuestBook#story()}), so the order in which the two loaders apply does not matter; the
 * story's problems are logged once the server has started and after each {@code /reload}, when the quests and the
 * town changes of the other mods are loaded too. The chapter gate reads it through {@link QuestBook#story()}
 * ({@link dev.carb.frontierquests.progress.StoryProgress}).
 */
public final class StoryLoader extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "frontier_story";
    public static final String FILE = "story";

    private StoryLoader() {
        super(new Gson(), DIRECTORY);
    }

    public static void register(IEventBus bus) {
        bus.addListener(AddReloadListenerEvent.class, e -> e.addListener(new StoryLoader()));
        bus.addListener(ServerStartedEvent.class, e -> logReport());
        bus.addListener(OnDatapackSyncEvent.class, e -> {
            if (e.getPlayer() == null)   // a /reload, not a player joining
                logReport();
        });
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<ValidationIssue> issues = new ArrayList<>();
        Story story = Story.EMPTY;
        ResourceLocation chosen = null;
        for (ResourceLocation id : files.keySet().stream().sorted().toList()) {
            if (!id.getPath().equals(FILE))
                continue;
            if (chosen != null) {
                FrontierQuests.LOGGER.warn("Story {} ignored: {} is the story", id, chosen);
                continue;
            }
            chosen = id;
            story = parse(id, files.get(id), issues);
        }
        for (ValidationIssue issue : issues)
            FrontierQuests.LOGGER.error("Story problem: {}", issue);
        Stories.set(story, chosen == null ? FrontierQuests.MODID : chosen.getNamespace());
    }

    /** Parses a story file; a file that does not read is reported in {@code issues} and gives {@link Story#EMPTY}. */
    public static Story parse(ResourceLocation id, JsonElement json, List<ValidationIssue> issues) {
        String file = "file " + id.getNamespace() + ":" + DIRECTORY + "/" + id.getPath() + ".json";
        var parsed = Story.CODEC.parse(JsonOps.INSTANCE, json);
        if (parsed.isError()) {
            String message = parsed.error().orElseThrow().message();
            issues.add(ValidationIssue.error(file, "story skipped: " + (message.length() > 400 ? message.substring(0, 400) + "..." : message)));
            return Story.EMPTY;
        }
        if (json instanceof JsonObject object) {
            unknownKeys(file, object, Story.FIELDS, issues);
            if (object.get("chapters") instanceof JsonArray chapters)
                for (int c = 0; c < chapters.size(); c++)
                    if (chapters.get(c) instanceof JsonObject chapter) {
                        String where = file + " chapters[" + c + "]";
                        unknownKeys(where, chapter, Chapter.FIELDS, issues);
                        if (chapter.get("missions") instanceof JsonArray missions)
                            for (int m = 0; m < missions.size(); m++)
                                if (missions.get(m) instanceof JsonObject mission)
                                    unknownKeys(where + " missions[" + m + "]", mission, Mission.FIELDS, issues);
                    }
        }
        return parsed.getOrThrow();
    }

    private static void unknownKeys(String where, JsonObject object, Set<String> known, List<ValidationIssue> issues) {
        for (String key : object.keySet())
            if (!known.contains(key))
                issues.add(ValidationIssue.warn(where, "unknown field '" + key + "' (ignored; a typo?)"));
    }

    /** Logs the chapters and the story's problems, with the givers registered so far. */
    private static void logReport() {
        QuestBook book = Quests.book();
        StoryIndex index = book.story();
        if (index.story().isEmpty())
            return;
        List<ValidationIssue> issues = QuestValidator.storyIssues(book, index, Givers.knownPredicate(), QuestValidator.registeredArrivals());
        for (ValidationIssue issue : issues) {
            if (issue.severity() == ValidationIssue.Severity.ERROR)
                FrontierQuests.LOGGER.error("Story problem: {}", issue);
            else
                FrontierQuests.LOGGER.warn("Story warning: {}", issue);
        }
        int quests = 0;
        for (int c = 0; c < index.chapterCount(); c++)
            quests += index.questsOf(c).size();
        FrontierQuests.LOGGER.info("Loaded the story: {} chapters{}, {} quests in them ({} problems)", index.chapterCount(),
                index.story().partial() ? " (partial)" : "", quests, issues.size());
    }
}
