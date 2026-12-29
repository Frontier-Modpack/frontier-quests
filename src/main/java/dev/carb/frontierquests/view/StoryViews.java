package dev.carb.frontierquests.view;

import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.api.view.StoryView;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.progress.StoryProgress;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.story.StoryIndex;
import dev.carb.frontierquests.story.Stories;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * Builds the story part of a player's journal ({@link StoryView}). Each quest of the
 * story under way (a mission, {@link dev.carb.frontierquests.api.view.QuestDyn#mission}) and each yellow offer goes
 * to the first mission of the chapter reached whose open goals still need it ({@link StoryProgress#missingFor}),
 * else to its own mission when that is in a chapter reached, else to the last part without a title: a quest of the
 * town of a chapter a companion reached never shows the title of a mission the player has not reached. Of a yellow
 * offer only its giver travels, never the quest; a step held back is not
 * an offer, so it is never here.
 */
public final class StoryViews {
    private StoryViews() {}

    /** The story part for this player, given his journal's quests; {@link StoryView#NONE} without a story file. */
    public static StoryView of(ServerPlayer player, List<QuestView> journal) {
        QuestBook book = Quests.book();
        StoryIndex index = book.story();
        int count = index.chapterCount();
        if (count == 0)
            return StoryView.NONE;
        QuestProgress prog = QuestProgress.get(player.server);
        UUID uuid = player.getUUID();
        int reached = StoryProgress.reached(prog, uuid);
        List<Chapter> chapters = index.story().chapters();

        // the missions the journal has a page for, in its order: the offers of the givers with no NPC, then those under way
        Set<String> under = new LinkedHashSet<>();
        for (QuestView view : journal)
            if (view.dyn().mission() && view.dyn().status() == QuestStatus.OFFERED && !view.info().teaser()
                    && !view.dyn().joinable())      // one to join has a group of its own
                under.add(view.id());
        for (QuestView view : journal)
            if (view.dyn().mission() && view.dyn().status() == QuestStatus.ACTIVE && !view.info().teaser())
                under.add(view.id());
        Set<String> done = new HashSet<>();                 // the quests completed, pages the journal has
        for (QuestView view : journal)
            if (view.dyn().status() == QuestStatus.COMPLETED && !view.info().teaser())
                done.add(view.id());
        Set<String> offers = QuestStates.missionOffers(player);
        Set<String> placed = new HashSet<>();
        List<StoryView.Part> parts = new ArrayList<>();

        if (reached < count)
            for (Mission mission : chapters.get(reached).missions()) {
                List<String> open = mission.goals().stream()
                        .filter(goal -> !StoryProgress.settled(book, prog, uuid, goal)).toList();
                Set<String> needed = new LinkedHashSet<>(StoryProgress.missingFor(book, prog, uuid, open));
                if (!open.isEmpty())    // a quest it includes belongs to it while it is open
                    needed.addAll(StoryProgress.missingFor(book, prog, uuid, mission.includes()));
                List<String> quests = new ArrayList<>(take(under, needed, placed));
                index.questsOf(mission).stream().filter(done::contains).forEach(quests::add);   // done, to read again
                parts.add(part(title(mission), open.isEmpty(), quests, givers(book, take(offers, needed, placed))));
            }

        // what is left: by its own mission when the player reached its chapter, else in the last part
        Map<Mission, Set<String>> earlierUnder = new LinkedHashMap<>(), earlierOffers = new LinkedHashMap<>();
        Set<String> looseUnder = new LinkedHashSet<>(), looseOffers = new LinkedHashSet<>();
        sortRest(index, reached, under, placed, earlierUnder, looseUnder);
        sortRest(index, reached, offers, placed, earlierOffers, looseOffers);
        Set<Mission> earlier = new LinkedHashSet<>(earlierUnder.keySet());
        earlier.addAll(earlierOffers.keySet());
        for (Mission mission : earlier)
            parts.add(part(title(mission), false, List.copyOf(earlierUnder.getOrDefault(mission, Set.of())),
                    givers(book, earlierOffers.getOrDefault(mission, Set.of()))));
        if (!looseUnder.isEmpty() || !looseOffers.isEmpty())
            parts.add(part(StoryView.Title.NONE, false, List.copyOf(looseUnder), givers(book, looseOffers)));

        List<StoryView.Past> past = new ArrayList<>();
        for (int c = 0; c < Math.min(reached, count); c++)
            past.add(past(book, index, prog, uuid, c, chapters.get(c), done));
        StoryView.Title chapter = reached < count ? title(reached, chapters.get(reached)) : StoryView.Title.NONE;
        return new StoryView(reached, chapter, parts, past);
    }

    /** A chapter closed: each mission, ticked when its goals are settled, with the quests of it the player completed. */
    private static StoryView.Past past(QuestBook book, StoryIndex index, QuestProgress prog, UUID player, int number,
                                       Chapter chapter, Set<String> done) {
        List<StoryView.Part> missions = new ArrayList<>();
        for (Mission mission : chapter.missions()) {
            boolean settled = mission.goals().stream().allMatch(goal -> StoryProgress.settled(book, prog, player, goal));
            List<String> quests = index.questsOf(mission).stream().filter(done::contains).toList();
            missions.add(part(title(mission), settled, quests, List.of()));
        }
        return new StoryView.Past(title(number, chapter), missions);
    }

    private static StoryView.Part part(StoryView.Title title, boolean done, List<String> quests, List<String> givers) {
        return new StoryView.Part(title, done, quests, givers);
    }

    /** The ids of {@code from} that {@code needed} holds and no part took yet, now taken. */
    private static List<String> take(Set<String> from, Set<String> needed, Set<String> placed) {
        List<String> out = new ArrayList<>();
        for (String id : from)
            if (needed.contains(id) && placed.add(id))
                out.add(id);
        return out;
    }

    /** Sorts the ids no mission of the chapter took: under their own mission of a chapter reached, else loose. */
    private static void sortRest(StoryIndex index, int reached, Set<String> ids, Set<String> placed,
                                 Map<Mission, Set<String>> byMission, Set<String> loose) {
        for (String id : ids) {
            if (placed.contains(id))
                continue;
            Mission mission = index.missionOf(id);
            int chapter = index.chapterOf(id);
            if (mission != null && chapter != Story.NO_CHAPTER && chapter < reached)
                byMission.computeIfAbsent(mission, m -> new LinkedHashSet<>()).add(id);
            else
                loose.add(id);
        }
    }

    /** The givers of the yellow offers, each once, in order; an offer nobody gives (found at a place) has none. */
    private static List<String> givers(QuestBook book, java.util.Collection<String> offers) {
        Set<String> out = new LinkedHashSet<>();
        for (String id : offers) {
            Quest quest = book.quest(id);
            if (quest != null)      // a giver of the journal is nobody to talk to: its offers are pages of the journal
                Givers.offeredBy(quest).filter(giver -> !Givers.inJournal(giver)).ifPresent(out::add);
        }
        return List.copyOf(out);
    }

    private static StoryView.Title title(int number, Chapter chapter) {
        return new StoryView.Title(number, Stories.chapterKey(chapter.id()), chapter.title());
    }

    private static StoryView.Title title(Mission mission) {
        return new StoryView.Title(-1, Stories.missionKey(mission.id()), mission.title());
    }
}
