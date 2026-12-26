package dev.carb.frontierquests.quest;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.Givers;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestChoice;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.quest.ValidationReport;

/**
 * Reads {@code data/<ns>/frontier_quests/<line>.json} on every data reload and publishes a new
 * {@link QuestBook} (the journals are sent again by the datapack sync that follows a reload). A broken quest is
 * reported with its file and position and skipped, the rest of its line
 * and the other files load; a broken line header skips that file.
 */
public final class QuestLoader extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "frontier_quests";

    private final DynamicOps<JsonElement> ops;

    private QuestLoader(RegistryAccess access) {
        super(new Gson(), DIRECTORY);
        this.ops = RegistryOps.create(JsonOps.INSTANCE, access);
    }

    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new QuestLoader(event.getRegistryAccess()));
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resourceManager, ProfilerFiller profiler) {
        publish(compose(files, ops));
    }

    /** The files, parsed and validated; nothing is published. */
    public static QuestBook compose(Map<ResourceLocation, JsonElement> files, DynamicOps<JsonElement> ops) {
        List<ValidationIssue> issues = new ArrayList<>();
        List<QuestLine> lines = new ArrayList<>();
        files.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> parseLine(e.getKey(), e.getValue(), ops, issues).ifPresent(lines::add));
        ValidationReport report = QuestValidator.validate(lines, issues, Givers.knownPredicate());
        return new QuestBook(lines, report);
    }

    private static void publish(QuestBook book) {
        Quests.set(book);
        ValidationReport report = book.report();
        for (ValidationIssue issue : report.issues()) {
            if (issue.severity() == ValidationIssue.Severity.ERROR)
                FrontierQuests.LOGGER.error("Quest problem: {}", issue);
            else
                FrontierQuests.LOGGER.warn("Quest warning: {}", issue);
        }
        FrontierQuests.LOGGER.info("Loaded {} quests in {} quest lines ({} errors, {} warnings)", book.questCount(),
                book.lines().size(), report.errors().size(), report.warnings().size());
    }

    /** Parses one file; a quest that fails is left out and reported in {@code issues}. */
    public static Optional<QuestLine> parseLine(ResourceLocation id, JsonElement json, DynamicOps<JsonElement> ops,
                                                List<ValidationIssue> issues) {
        String file = "file " + id.getNamespace() + ":" + DIRECTORY + "/" + id.getPath() + ".json";
        if (!(json instanceof JsonObject object)) {
            issues.add(ValidationIssue.error(file, "the file must contain a JSON object"));
            return Optional.empty();
        }
        var header = QuestLine.Header.CODEC.codec().parse(ops, object);
        if (header.isError()) {
            issues.add(ValidationIssue.error(file, "line skipped: " + shorten(header.error().orElseThrow().message())));
            return Optional.empty();
        }
        unknownKeys(file, object, QuestLine.FIELDS, issues);
        if (object.has("line") && !object.get("line").getAsString().equals(id.getPath()))
            issues.add(ValidationIssue.warn(file, "'line' says '" + object.get("line").getAsString()
                    + "' but the file name makes the line '" + id.getPath() + "'; the file name wins"));

        QuestLine.Header h = header.getOrThrow();
        List<Quest> quests = new ArrayList<>();
        JsonElement array = object.get("quests");
        if (array != null && !(array instanceof JsonArray))
            issues.add(ValidationIssue.error(file, "'quests' must be a list"));
        else if (array != null) {
            JsonArray list = (JsonArray) array;
            for (int i = 0; i < list.size(); i++) {
                JsonElement element = list.get(i);
                String where = file + " quests[" + i + "]" + questName(element);
                var parsed = Quest.CODEC.parse(ops, element);
                if (parsed.isError()) {
                    issues.add(ValidationIssue.error(where, "quest skipped: " + shorten(parsed.error().orElseThrow().message())));
                    continue;
                }
                if (element instanceof JsonObject questObject)
                    unknownKeys(where, questObject, Quest.FIELDS, issues);
                quests.add(parsed.getOrThrow().attach(id, h.giver()));
            }
        }
        return Optional.of(new QuestLine(id, h.title(), h.giver(), List.copyOf(quests), choices(file, object, ops, issues)));
    }

    /** The {@code choices} of a line, one by one: a broken choice is left out (its quests stay ordinary offers) and reported. */
    private static List<QuestChoice> choices(String file, JsonObject object, DynamicOps<JsonElement> ops,
                                             List<ValidationIssue> issues) {
        JsonElement array = object.get("choices");
        if (array == null)
            return List.of();
        if (!(array instanceof JsonArray list)) {
            issues.add(ValidationIssue.error(file, "'choices' must be a list"));
            return List.of();
        }
        List<QuestChoice> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            JsonElement element = list.get(i);
            String where = file + " choices[" + i + "]" + questName(element);
            var parsed = QuestChoice.CODEC.parse(ops, element);
            if (parsed.isError()) {
                issues.add(ValidationIssue.error(where, "choice skipped: " + shorten(parsed.error().orElseThrow().message())));
                continue;
            }
            if (element instanceof JsonObject choiceObject)
                unknownKeys(where, choiceObject, QuestChoice.FIELDS, issues);
            out.add(parsed.getOrThrow());
        }
        return List.copyOf(out);
    }

    /** DFU errors can quote the whole object that failed. */
    private static String shorten(String message) {
        return message.length() <= 400 ? message : message.substring(0, 400) + "...";
    }

    private static String questName(JsonElement element) {
        if (element instanceof JsonObject o && o.get("id") != null && o.get("id").isJsonPrimitive())
            return " (" + o.get("id").getAsString() + ")";
        return "";
    }

    private static void unknownKeys(String where, JsonObject object, Set<String> known, List<ValidationIssue> issues) {
        for (String key : object.keySet())
            if (!known.contains(key))
                issues.add(ValidationIssue.warn(where, "unknown field '" + key + "' (ignored; a typo?)"));
    }
}
