package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.PlayMode;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.story.StoryIndex;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.task.RestoreTask;
import dev.carb.frontierquests.api.task.SiteTask;
import dev.carb.frontierquests.api.task.TriggerTask;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import dev.carb.frontierquests.api.quest.ColonyMember;

/**
 * A shared quest ({@code together}) goes ahead only with everybody on board: as long as an
 * active member of the {@link Colony} (online, or seen recently) has not taken it (ACTIVE or COMPLETED), nobody
 * completes it. If a mod changes the world for such a quest (the last blow of a restoration, a mine puzzle), its code asks
 * {@link #missing(MinecraftServer, ResourceLocation)} first. Members offline hold everybody back until they are inactive
 * for long enough or removed. The trigger index belongs to the quest book and is rebuilt when it changes.
 * <p>
 * All this is {@link PlayMode#TOGETHER}. In a world where each player follows their own story ({@link PlayMode#SEPARATE},
 * {@link WorldMode}) only the shared quests of a chapter with {@code waits_for_all} wait, until a player who has one of
 * them chooses to go on without those missing ({@link #goAhead}).
 */
public final class Together {
    private static QuestBook indexed;
    private static Map<ResourceLocation, List<Quest>> byTrigger = Map.of();

    private Together() {}

    /** Whether each player of this world follows their own story. */
    public static boolean separate(MinecraftServer server) {
        return WorldMode.get(server).mode() == PlayMode.SEPARATE;
    }

    /** Whether this quest waits for every active member in this world now, whether or not somebody is missing. */
    public static boolean waits(MinecraftServer server, Quest quest) {
        if (!quest.together() || !separate(server))
            return quest.together();
        Chapter chapter = chapterThatWaits(quest);
        return chapter != null && !WorldMode.get(server).wentAhead(chapter.id());
    }

    /**
     * Whether anybody's progress meets the requirements of this quest and reaches its chapter for everybody. A quest done
     * by one player at a time belongs to the town in both modes. A choice ({@code excludes}) is not asked here: it holds
     * for the whole world in both modes ({@link Quest#townQuest}).
     */
    public static boolean sharesProgress(MinecraftServer server, Quest quest) {
        return quest.oneAtATime() || quest.together() && !separate(server);
    }

    /** The chapter with {@code waits_for_all} whose missions hold this quest, or null. */
    @Nullable
    private static Chapter chapterThatWaits(Quest quest) {
        StoryIndex story = Quests.book().story();
        int at = story.chapterOf(quest.id());
        Chapter chapter = at == Story.NO_CHAPTER ? null : story.story().chapters().get(at);
        return chapter != null && chapter.waitsForAll() ? chapter : null;
    }

    /**
     * Whether this player may choose to go on without those missing: each follows their own story, the player has the quest
     * under way and it waits for somebody.
     */
    public static boolean canGoAhead(ServerPlayer player, Quest quest) {
        return separate(player.server) && QuestStates.status(player, quest) == QuestStatus.ACTIVE
                && !missing(player.server, quest).isEmpty();
    }

    /** Goes on without those missing, for the whole chapter of this quest. Returns whether the player could choose it. */
    public static boolean goAhead(ServerPlayer player, Quest quest) {
        if (!canGoAhead(player, quest))
            return false;
        WorldMode.goAhead(player.server, chapterThatWaits(quest).id());
        return true;
    }

    /** The active members who have not taken this quest yet; empty for a quest that waits for nobody ({@link #waits}). */
    public static List<ColonyMember> missing(MinecraftServer server, Quest quest) {
        if (!waits(server, quest))
            return List.of();
        return Colony.activeMembers(server).stream().filter(m -> !aboard(server, m.id(), quest)).toList();
    }

    /** The active members who have not taken some {@code together} quest that waits for this trigger. */
    public static List<ColonyMember> missing(MinecraftServer server, ResourceLocation trigger) {
        List<Quest> quests = index().getOrDefault(trigger, List.of());
        if (quests.isEmpty())
            return List.of();
        Set<ColonyMember> out = new LinkedHashSet<>();
        for (Quest quest : quests)
            out.addAll(missing(server, quest));
        return List.copyOf(out);
    }

    /**
     * Whether this player has taken (ACTIVE or COMPLETED) every quest that waits for everybody and for this trigger;
     * true when none waits ({@link #waits}). What the player can do about a world change held back: nothing if true (the others are
     * missing), take the quest if false.
     */
    public static boolean aboard(MinecraftServer server, UUID player, ResourceLocation trigger) {
        for (Quest quest : index().getOrDefault(trigger, List.of()))
            if (waits(server, quest) && !aboard(server, player, quest))
                return false;
        return true;
    }

    private static boolean aboard(MinecraftServer server, UUID member, Quest quest) {
        QuestStatus status = QuestStates.status(server, member, quest);
        return status == QuestStatus.ACTIVE || status == QuestStatus.COMPLETED;
    }

    /** The {@code together} quests of the book by the triggers their tasks wait for. */
    private static Map<ResourceLocation, List<Quest>> index() {
        QuestBook book = Quests.book();
        if (book != indexed) {
            Map<ResourceLocation, List<Quest>> map = new HashMap<>();
            for (Quest quest : book.quests())
                if (quest.together())
                    for (var task : quest.tasks())
                        if (task.def() instanceof TriggerTask trigger)
                            map.computeIfAbsent(trigger.id(), k -> new ArrayList<>()).add(quest);
                        else if (task.def() instanceof RestoreTask restore)
                            map.computeIfAbsent(restore.finishedTrigger(), k -> new ArrayList<>()).add(quest);
                        else if (task.def() instanceof SiteTask site)
                            map.computeIfAbsent(site.finishedTrigger(), k -> new ArrayList<>()).add(quest);
            byTrigger = map;
            indexed = book;
        }
        return byTrigger;
    }
}
