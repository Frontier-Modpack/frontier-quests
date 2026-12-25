package dev.carb.frontierquests.story;

import dev.carb.frontierquests.api.TownChangeState;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.Requirement;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.quest.JournalGiver;
import dev.carb.frontierquests.quest.QuestBook;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public final class StoryIndex {
    public static final StoryIndex EMPTY = new StoryIndex(Story.EMPTY);

    private final Story story;
    private final Map<String, Integer> chapterOf = new HashMap<>();
    private final Map<String, Mission> missionOf = new HashMap<>();
    private final List<List<String>> contents = new ArrayList<>();
    private final List<List<String>> goals = new ArrayList<>();
    private final Map<String, Integer> opensAt = new HashMap<>();
    private final Map<String, Integer> chapterIndex = new HashMap<>();
    private final Map<String, Integer> neededFrom = new HashMap<>();
    private final Map<String, Integer> sideChapter = new HashMap<>();
    private final List<List<String>> sideQuests = new ArrayList<>();
    private final List<ValidationIssue> issues = new ArrayList<>();

    private StoryIndex(Story story) {
        this.story = story;
    }

    public static StoryIndex build(Story story, QuestBook book) {
        return build(story, book, TownChangeState::earnedBy);
    }

    public static StoryIndex build(Story story, QuestBook book, Function<ResourceLocation, Optional<String>> earnedBy) {
        StoryIndex index = new StoryIndex(story);
        if (!story.isEmpty())
            index.fill(book, earnedBy);
        return index;
    }

    private void fill(QuestBook book, Function<ResourceLocation, Optional<String>> earnedBy) {
        List<Chapter> chapters = story.chapters();
        Set<String> chapterIds = new HashSet<>(), missionIds = new HashSet<>();
        for (int c = 0; c < chapters.size(); c++) {
            Chapter chapter = chapters.get(c);
            contents.add(new ArrayList<>());
            List<String> chapterGoals = new ArrayList<>();
            String where = where(c);
            if (!chapterIds.add(chapter.id()))
                issues.add(ValidationIssue.error(where, "duplicate chapter id"));
            chapterIndex.putIfAbsent(chapter.id(), c);
            if (chapter.missions().isEmpty())
                issues.add(ValidationIssue.error(where, "a chapter needs at least one mission"));
            for (String giver : chapter.opens()) {
                Integer first = opensAt.putIfAbsent(giver, c);
                if (first != null)
                    issues.add(ValidationIssue.error(where, "giver '" + giver + "' is already opened by chapter " + first));
            }
            for (Mission mission : chapter.missions()) {
                String at = where + " mission " + mission.id();
                if (!missionIds.add(mission.id()))
                    issues.add(ValidationIssue.error(at, "duplicate mission id"));
                if (mission.goals().isEmpty())
                    issues.add(ValidationIssue.error(at, "a mission needs at least one goal"));
                chapterGoals.addAll(mission.goals());
                for (String id : named(mission)) {
                    if (book.quest(id) == null)
                        issues.add(ValidationIssue.error(at, "names unknown quest '" + id + "'"));
                    else if (chapterOf.containsKey(id))
                        issues.add(ValidationIssue.error(at, "quest '" + id + "' is already in chapter " + chapterOf.get(id)
                                + " (mission " + missionOf.get(id).id() + "): a quest belongs to one chapter only"));
                    else
                        put(id, c, mission);
                }
            }
            goals.add(List.copyOf(chapterGoals));
        }
        String journal = JournalGiver.DEFAULT.id();
        if (book.givers().contains(journal) && Givers.inJournal(journal))
            opensAt.putIfAbsent(journal, 0);
        for (int c = 0; c < chapters.size(); c++)
            for (Mission mission : chapters.get(c).missions())
                for (String id : named(mission))
                    if (missionOf.get(id) == mission)
                        pull(book.quest(id), c, mission, book, earnedBy);
        contents.replaceAll(List::copyOf);
        for (int c = 0; c < chapters.size(); c++)
            for (String id : contents.get(c))
                for (List<String> group : branches(book.quest(id)))
                    for (String branch : group)
                        need(branch, c, book, earnedBy);
        sideChapters(book, earnedBy);
    }

    private void sideChapters(QuestBook book, Function<ResourceLocation, Optional<String>> earnedBy) {
        for (int c = 0; c < story.chapters().size(); c++)
            sideQuests.add(new ArrayList<>());
        for (Quest quest : book.quests()) {
            if (quest.chapter().isEmpty())
                continue;
            Integer at = chapterIndex.get(quest.chapter());
            if (at == null)
                issues.add(ValidationIssue.warn(quest.id(), "'chapter' names '" + quest.chapter() + "', which is no chapter of the story: the quest only follows its giver"));
            else if (chapterOf.containsKey(quest.id()))
                issues.add(ValidationIssue.error(quest.id(), "'chapter' on a quest of mission " + missionOf.get(quest.id()).id()
                        + ": a mission's quests take their chapter from the story"));
            else {
                sideChapter.put(quest.id(), at);
                sideQuests.get(at).add(quest.id());
            }
        }
        for (Map.Entry<String, Integer> entry : sideChapter.entrySet()) {
            Quest quest = book.quest(entry.getKey());
            for (String id : hardRequirements(quest, earnedBy)) {
                int from = Math.max(chapterOf.getOrDefault(id, Story.NO_CHAPTER), sideChapter.getOrDefault(id, Story.NO_CHAPTER));
                if (from > entry.getValue())
                    issues.add(ValidationIssue.error(quest.id(), "'chapter' " + quest.chapter() + " comes before '" + id
                            + "', which it requires and which comes in chapter " + from + ": a requirement comes in the same chapter or before"));
            }
        }
        sideQuests.replaceAll(List::copyOf);
    }

    private void need(String id, int chapter, QuestBook book, Function<ResourceLocation, Optional<String>> earnedBy) {
        Quest quest = book.quest(id);
        if (quest == null || chapterOf.containsKey(id) || neededFrom.containsKey(id))
            return;
        neededFrom.put(id, chapter);
        for (String required : hardRequirements(quest, earnedBy))
            need(required, chapter, book, earnedBy);
        for (List<String> group : branches(quest))
            for (String branch : group)
                need(branch, chapter, book, earnedBy);
    }

    private static List<String> named(Mission mission) {
        if (mission.includes().isEmpty())
            return mission.goals();
        List<String> all = new ArrayList<>(mission.goals());
        all.addAll(mission.includes());
        return all;
    }

    private void put(String id, int chapter, Mission mission) {
        chapterOf.put(id, chapter);
        missionOf.put(id, mission);
        contents.get(chapter).add(id);
    }

    private void pull(Quest quest, int chapter, Mission mission, QuestBook book, Function<ResourceLocation, Optional<String>> earnedBy) {
        for (String id : hardRequirements(quest, earnedBy)) {
            Quest needed = book.quest(id);
            if (needed == null)
                continue;
            Integer at = chapterOf.get(id);
            if (at != null) {
                if (at > chapter)
                    issues.add(ValidationIssue.error(where(chapter), "quest '" + quest.id() + "' requires '" + id
                            + "', which is in chapter " + at + ": a requirement must be in the same chapter or before"));
                continue;
            }
            if (releasedBy(needed, chapter))
                continue;
            put(id, chapter, mission);
            pull(needed, chapter, mission, book, earnedBy);
        }
    }

    private boolean releasedBy(Quest quest, int chapter) {
        Integer from = quest.chapter().isEmpty() ? null : chapterIndex.get(quest.chapter());
        if (from == null || from > chapter)
            return false;
        Optional<String> giver = quest.giver();
        if (giver.isEmpty())
            return true;
        Integer opens = opensAt.get(giver.get());
        return opens != null && opens <= chapter;
    }

    public static List<String> hardRequirements(Quest quest, Function<ResourceLocation, Optional<String>> earnedBy) {
        List<String> out = new ArrayList<>();
        if (quest.requiresMode() != Quest.RequiresMode.ANY)
            for (String requirement : quest.requires())
                parse(requirement).ifPresent(out::add);
        for (ResourceLocation change : quest.requiresChange())
            earnedBy.apply(change).filter(id -> !id.isBlank()).ifPresent(out::add);
        return out;
    }

    public static List<List<String>> branches(Quest quest) {
        List<List<String>> out = new ArrayList<>(2);
        if (quest.requiresMode() == Quest.RequiresMode.ANY && !quest.requires().isEmpty())
            out.add(quest.requires().stream().map(StoryIndex::parse).flatMap(Optional::stream).toList());
        if (!quest.requiresAny().isEmpty())
            out.add(quest.requiresAny().stream().map(StoryIndex::parse).flatMap(Optional::stream).toList());
        return out;
    }

    private static Optional<String> parse(String requirement) {
        try {
            return Optional.of(Requirement.parse(requirement).questId());
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private String where(int chapter) {
        return "story chapter " + chapter + " (" + story.chapters().get(chapter).id() + ")";
    }

    public Story story() {
        return story;
    }

    public int chapterCount() {
        return story.chapters().size();
    }

    public int chapterOf(String questId) {
        return chapterOf.getOrDefault(questId, Story.NO_CHAPTER);
    }

    @Nullable
    public Mission missionOf(String questId) {
        return missionOf.get(questId);
    }

    public List<String> goalsOf(int chapter) {
        return chapter >= 0 && chapter < goals.size() ? goals.get(chapter) : List.of();
    }

    public List<String> questsOf(int chapter) {
        return chapter >= 0 && chapter < contents.size() ? contents.get(chapter) : List.of();
    }

    public List<String> questsOf(Mission mission) {
        int chapter = -1;
        for (int c = 0; c < story.chapters().size() && chapter < 0; c++)
            if (story.chapters().get(c).missions().contains(mission))
                chapter = c;
        return questsOf(chapter).stream().filter(id -> missionOf.get(id) == mission).toList();
    }

    public int opensAt(String giver) {
        return opensAt.getOrDefault(giver, Story.NO_CHAPTER);
    }

    public int indexOf(String chapterId) {
        return chapterIndex.getOrDefault(chapterId, Story.NO_CHAPTER);
    }

    public int neededFrom(String questId) {
        return neededFrom.getOrDefault(questId, Story.NO_CHAPTER);
    }

    public int sideChapterOf(String questId) {
        return sideChapter.getOrDefault(questId, Story.NO_CHAPTER);
    }

    public List<String> sideQuestsOf(int chapter) {
        return chapter >= 0 && chapter < sideQuests.size() ? sideQuests.get(chapter) : List.of();
    }

    public Set<String> openedGivers() {
        return Collections.unmodifiableSet(opensAt.keySet());
    }

    public List<ValidationIssue> issues() {
        return Collections.unmodifiableList(issues);
    }
}
