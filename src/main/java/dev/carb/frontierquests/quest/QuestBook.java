package dev.carb.frontierquests.quest;

import dev.carb.frontierquests.api.task.QuestsTask;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestCatalog;
import dev.carb.frontierquests.api.quest.QuestChoice;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.api.quest.QuestVariant;
import dev.carb.frontierquests.api.quest.Requirement;
import dev.carb.frontierquests.api.quest.Task;
import dev.carb.frontierquests.api.quest.ValidationReport;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.story.Stories;
import dev.carb.frontierquests.story.StoryIndex;
import dev.carb.frontierquests.trade.Trade;
import dev.carb.frontierquests.trade.TradeIndex;
import dev.carb.frontierquests.trade.Trades;

/**
 * An immutable snapshot of every quest line and quest, with the indices the engine needs. A reload builds a
 * new one and swaps it in ({@link Quests#set}); hold on to one only for as long as you use it. If two lines
 * define the same quest id the first (by line id) wins and the copy is dropped.
 */
public final class QuestBook implements QuestCatalog {
    public static final QuestBook EMPTY = new QuestBook(List.of(), ValidationReport.EMPTY);

    private final Map<ResourceLocation, QuestLine> lines = new LinkedHashMap<>();
    private final Map<String, Quest> quests = new LinkedHashMap<>();
    private final Map<String, List<Quest>> byGiver;
    private final Map<ResourceLocation, List<Quest>> byAcceptBlock;
    private final Map<String, List<Quest>> dependents;
    private final Map<String, List<Required>> required;
    private final Map<String, List<Required>> requiredAny;
    private final Map<String, List<Quest>> watchers;
    private final List<Quest> withStart;
    private final List<Album> albums;
    /** The album page each collector holds, and the page each piece sits on (the first, if a piece is listed twice). */
    private final Map<String, Album> pageOf = new java.util.HashMap<>(), pieceOf = new java.util.HashMap<>();
    private final List<Quest> withDrops;
    private final Set<ResourceLocation> variantCounters;
    private final Map<ResourceLocation, String> homeGivers;
    /** The choices of every line by id, and the choice each of their quests belongs to (the first, if listed twice). */
    private final Map<String, QuestChoice> choices = new LinkedHashMap<>();
    private final Map<String, QuestChoice> choiceOf = new java.util.HashMap<>();
    /** The quests some quest names in its {@code excludes}. */
    private final Set<String> excludedByOthers = new java.util.HashSet<>();
    private final ValidationReport report;
    /** The chapters of the story over this book, for the story they were worked out from (see {@link #story()}). */
    private volatile StoryIndex storyIndex;
    /** Which quest is of which trade, for the trades it was worked out from (see {@link #trades()}). */
    private volatile TradeIndex tradeIndex;

    public QuestBook(Collection<QuestLine> input, ValidationReport report) {
        this.report = report;
        for (QuestLine line : input) {
            List<Quest> kept = new ArrayList<>();
            for (Quest quest : line.quests())
                if (quests.putIfAbsent(quest.id(), quest) == null)
                    kept.add(quest);
            lines.put(line.id(), new QuestLine(line.id(), line.title(), line.giver(), List.copyOf(kept), line.choices()));
            for (QuestChoice choice : line.choices())
                if (!quests.containsKey(choice.id()) && choices.putIfAbsent(choice.id(), choice) == null)
                    for (String quest : choice.quests())
                        choiceOf.putIfAbsent(quest, choice);
        }
        Map<String, List<Quest>> giverMap = new LinkedHashMap<>();
        Map<ResourceLocation, List<Quest>> acceptMap = new LinkedHashMap<>();
        Map<String, List<Quest>> dependentMap = new LinkedHashMap<>();
        Map<String, List<Quest>> watcherMap = new LinkedHashMap<>();
        List<Quest> starts = new ArrayList<>();
        List<Quest> drops = new ArrayList<>();
        Set<ResourceLocation> counters = new java.util.HashSet<>();
        for (Quest quest : quests.values()) {
            for (QuestVariant variant : quest.variants())
                counters.addAll(variant.when().counters());
            quest.giver().ifPresent(g -> giverMap.computeIfAbsent(g, k -> new ArrayList<>()).add(quest));
            quest.acceptAt().ifPresent(b -> acceptMap.computeIfAbsent(b, k -> new ArrayList<>()).add(quest));
            excludedByOthers.addAll(quest.excludes());
            for (String id : quest.allRequirements()) {
                try {
                    List<Quest> waiting = dependentMap.computeIfAbsent(Requirement.parse(id).questId(), k -> new ArrayList<>());
                    if (waiting.isEmpty() || waiting.get(waiting.size() - 1) != quest)   // named twice (in both lists)
                        waiting.add(quest);
                } catch (IllegalArgumentException ignored) {
                    // The validator reports malformed requirements.
                }
            }
            for (Task task : quest.tasks())
                if (task.def() instanceof QuestsTask watching)
                    for (String id : watching.quests().stream().map(QuestsTask::entry)
                            .filter(java.util.Objects::nonNull).map(Requirement::questId).distinct().toList())
                        watcherMap.computeIfAbsent(id, k -> new ArrayList<>()).add(quest);
            if (quest.hasStart())
                starts.add(quest);
            if (!quest.drops().isEmpty())
                drops.add(quest);
        }
        this.byGiver = freeze(giverMap);
        this.byAcceptBlock = freeze(acceptMap);
        this.dependents = freeze(dependentMap);
        Map<String, List<Required>> requiredMap = new java.util.HashMap<>();
        Map<String, List<Required>> requiredAnyMap = new java.util.HashMap<>();
        for (Quest quest : quests.values()) {
            if (!quest.requires().isEmpty())
                requiredMap.put(quest.id(), read(quest.requires()));
            if (!quest.requiresAny().isEmpty())
                requiredAnyMap.put(quest.id(), read(quest.requiresAny()));
        }
        this.required = Collections.unmodifiableMap(requiredMap);
        this.requiredAny = Collections.unmodifiableMap(requiredAnyMap);
        this.watchers = freeze(watcherMap);
        this.withStart = List.copyOf(starts);
        this.albums = albums(quests.values(), quests);
        for (Album album : albums) {
            pageOf.put(album.collector().id(), album);
            for (Quest piece : album.pieces())
                pieceOf.putIfAbsent(piece.id(), album);
        }
        this.withDrops = List.copyOf(drops);
        this.variantCounters = Set.copyOf(counters);
        this.homeGivers = homeGivers(quests.values());
    }

    /**
     * Who each line belongs to: the giver who hands out the most of its quests (on a tie the first one in the book). A
     * line is a giver's own when it belongs to them; the others it offers are lines lent to it.
     */
    private static Map<ResourceLocation, String> homeGivers(Collection<Quest> all) {
        Map<ResourceLocation, Map<String, Integer>> counts = new LinkedHashMap<>();
        for (Quest quest : all)   // every quest of the book sits in a line
            quest.giver().ifPresent(g -> counts.computeIfAbsent(quest.line(), k -> new LinkedHashMap<>()).merge(g, 1, Integer::sum));
        Map<ResourceLocation, String> out = new java.util.HashMap<>();
        counts.forEach((line, byGiver) -> {
            String owner = null;
            int most = 0;
            for (Map.Entry<String, Integer> e : byGiver.entrySet())
                if (e.getValue() > most) {
                    owner = e.getKey();
                    most = e.getValue();
                }
            out.put(line, owner);
        });
        return Collections.unmodifiableMap(out);
    }

    /** Whether the line is this giver's own: the one who hands out the most of its quests (see {@link #homeGivers}). */
    public boolean isHomeLine(ResourceLocation line, String giver) {
        return giver.equals(homeGivers.get(line));
    }

    private static <K> Map<K, List<Quest>> freeze(Map<K, List<Quest>> map) {
        map.replaceAll((k, v) -> List.copyOf(v));
        return Collections.unmodifiableMap(map);
    }

    public Collection<QuestLine> lines() {
        return Collections.unmodifiableCollection(lines.values());
    }

    @Nullable
    public QuestLine line(ResourceLocation id) {
        return lines.get(id);
    }

    public Collection<Quest> quests() {
        return Collections.unmodifiableCollection(quests.values());
    }

    @Nullable
    public Quest quest(String id) {
        return quests.get(id);
    }

    public int questCount() {
        return quests.size();
    }

    /** The choices of every line ({@code choices}), in book order. */
    public Collection<QuestChoice> choices() {
        return Collections.unmodifiableCollection(choices.values());
    }

    /** The choice with this id, or null. */
    @Nullable
    public QuestChoice choice(String id) {
        return choices.get(id);
    }

    /** The choice this quest is one answer of, or null. */
    @Nullable
    public QuestChoice choiceOf(String questId) {
        return choiceOf.get(questId);
    }

    /** Whether some quest of the book closes this one once taken ({@code excludes}). */
    public boolean isExcludedByAnother(String questId) {
        return excludedByOthers.contains(questId);
    }

    /** The quests a giver offers (its own and those inherited from a line). */
    public List<Quest> byGiver(String giver) {
        return byGiver.getOrDefault(giver, List.of());
    }

    /** The quests taken by using this block ({@code accept_at}), in book order. */
    public List<Quest> acceptedAt(ResourceLocation block) {
        return byAcceptBlock.getOrDefault(block, List.of());
    }

    public Set<String> givers() {
        return byGiver.keySet();
    }

    /**
     * One entry of a quest's {@code requires}, read once when the book is built: the requirement (null if it is
     * malformed; the validator reports it) and the quest it names (null if the book has none).
     */
    public record Required(@Nullable Requirement requirement, @Nullable Quest quest) {}

    /** The {@code requires} of a quest, in its order. Asked for every quest at each journal sync, so it never parses. */
    public List<Required> required(Quest quest) {
        if (quest.requires().isEmpty())
            return List.of();
        // a quest of another book (a reload in between, a test) is read on the spot
        return quests.get(quest.id()) == quest ? required.get(quest.id()) : read(quest.requires());
    }

    /** The {@code requires_any} of a quest, in its order, read once like {@link #required}. */
    public List<Required> requiredAny(Quest quest) {
        if (quest.requiresAny().isEmpty())
            return List.of();
        return quests.get(quest.id()) == quest ? requiredAny.get(quest.id()) : read(quest.requiresAny());
    }

    private List<Required> read(List<String> ids) {
        List<Required> out = new ArrayList<>(ids.size());
        for (String id : ids) {
            try {
                Requirement requirement = Requirement.parse(id);
                out.add(new Required(requirement, quests.get(requirement.questId())));
            } catch (IllegalArgumentException e) {
                out.add(new Required(null, null));
            }
        }
        return Collections.unmodifiableList(out);
    }

    /** The quests that list this one in their {@code requires} or {@code requires_any}: offered or hidden again when it changes. */
    public List<Quest> dependents(String questId) {
        return dependents.getOrDefault(questId, List.of());
    }

    /** The quests with a {@code quests} task that asks for this one: their progress changes when it is completed. */
    public List<Quest> watchers(String questId) {
        return watchers.getOrDefault(questId, List.of());
    }

    /**
     * A collection as the journal shows it: the quest that collects ({@code collector}, with a {@code quests} task) and
     * its pieces, the collection quests that task lists, in the order written.
     */
    public record Album(Quest collector, List<Quest> pieces) {}

    /** The collections of the book, in book order. */
    public List<Album> albums() {
        return albums;
    }

    /**
     * The album page this quest collects ({@link Album#collector}), or null: a page of the Album of the journal, never offered, opened by its first piece and closed by showing it to its giver.
     */
    @Nullable
    public Album albumPage(Quest quest) {
        return pageOf.get(quest.id());
    }

    /** Whether the quest is the collector of an album page. */
    public boolean isAlbumPage(Quest quest) {
        return pageOf.containsKey(quest.id());
    }

    /** The album page this quest is a piece of, or null. */
    @Nullable
    public Album albumWithPiece(Quest quest) {
        return pieceOf.get(quest.id());
    }

    private static List<Album> albums(Collection<Quest> all, Map<String, Quest> byId) {
        List<Album> out = new ArrayList<>();
        for (Quest quest : all) {
            if (!quest.collection())
                continue;
            List<Quest> pieces = new ArrayList<>();
            for (Task task : quest.tasks())
                if (task.def() instanceof QuestsTask listed)
                    for (String entry : listed.quests()) {
                        Requirement parsed = QuestsTask.entry(entry);
                        Quest piece = parsed == null ? null : byId.get(parsed.questId());
                        if (piece != null && piece != quest && piece.collection() && !pieces.contains(piece))
                            pieces.add(piece);
                    }
            if (!pieces.isEmpty())
                out.add(new Album(quest, List.copyOf(pieces)));
        }
        return List.copyOf(out);
    }

    /** The quests given by an event ({@code start}). */
    public List<Quest> withStart() {
        return withStart;
    }

    /** The quests whose active state makes mobs drop items ({@code drops}). */
    public List<Quest> withDrops() {
        return withDrops;
    }

    /** Whether a description variant of some quest reads this counter: when it changes, pages may change. */
    public boolean variantsRead(ResourceLocation counter) {
        return variantCounters.contains(counter);
    }

    public ValidationReport report() {
        return report;
    }

    /**
     * The chapters of the loaded story over this book ({@link StoryIndex}), worked out the first time they are asked
     * and kept until the story or the book is swapped: on a reload the quests and the story load in either order.
     */
    public StoryIndex story() {
        Story current = Stories.story();
        StoryIndex index = storyIndex;
        if (index == null || index.story() != current) {
            index = StoryIndex.build(current, this);
            storyIndex = index;
        }
        return index;
    }

    /** The loaded trades over this book ({@link TradeIndex}), worked out when first asked and again when they are swapped. */
    public TradeIndex trades() {
        List<Trade> current = Trades.all();
        TradeIndex index = tradeIndex;
        if (index == null || index.trades() != current) {
            index = TradeIndex.build(current, this);
            tradeIndex = index;
        }
        return index;
    }

    /** The chapter of the story that holds this quest, or {@link Story#NO_CHAPTER}. */
    public int chapterOf(String questId) {
        return story().chapterOf(questId);
    }

    /** The mission of the story that holds this quest, or null. */
    @Nullable
    public Mission missionOf(String questId) {
        return story().missionOf(questId);
    }

    /** The goals of the missions of a chapter: when all are done (or closed by a choice) the next chapter opens. */
    public List<String> goalsOf(int chapter) {
        return story().goalsOf(chapter);
    }

    /** The chapter from which this giver's side quests open, or {@link Story#NO_CHAPTER}. */
    public int opensAt(String giver) {
        return story().opensAt(giver);
    }
}
