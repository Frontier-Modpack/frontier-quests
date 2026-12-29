package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.ColonyMember;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestState;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * Joining a companion from the journal: a shared quest ({@code together}) of an NPC that another active member of the
 * {@link Colony} has under way can be accepted there, wherever the player is. The first to take it still goes to the
 * NPC, and so does whoever finds the companions already done with it. Choices are never joined: they are answered to
 * the NPC. Whoever is behind in the story may join too, in both modes of the world ({@link Together#sharesProgress}). The
 * client only asks: everything is decided here again.
 */
public final class Joining {
    private Joining() {}

    /** Accepts the quest for a player who may join it now. */
    public static boolean join(ServerPlayer player, Quest quest) {
        return !companions(player, quest).isEmpty() && QuestStates.join(player, quest.id()) == AcceptResult.OK;
    }

    /** The companions the player may join on this quest now; empty when it cannot be joined. */
    public static List<ColonyMember> companions(ServerPlayer player, Quest quest) {
        if (!joinableKind(quest))
            return List.of();
        return joinable(player, quest, others(player));
    }

    /** For each quest the player may join now, in book order, the names of the companions who have it under way. */
    public static Map<String, List<String>> offers(ServerPlayer player) {
        List<ColonyMember> others = others(player);
        if (others.isEmpty())
            return Map.of();
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (Quest quest : Quests.book().quests()) {
            if (!joinableKind(quest))
                continue;
            List<ColonyMember> companions = joinable(player, quest, others);
            if (!companions.isEmpty())
                out.put(quest.id(), companions.stream().map(ColonyMember::name).toList());
        }
        return out;
    }

    /** Whether the quest is of the kind that is joined from the journal, whoever has it. */
    private static boolean joinableKind(Quest quest) {
        if (!quest.together() || quest.hidden() || quest.acceptedAtBlock() || !quest.excludes().isEmpty())
            return false;
        QuestBook book = Quests.book();
        return quest.giver().filter(giver -> !Givers.inJournal(giver)).isPresent()
                && book.choiceOf(quest.id()) == null && !book.isExcludedByAnother(quest.id());
    }

    private static List<ColonyMember> others(ServerPlayer player) {
        UUID self = player.getUUID();
        return Colony.activeMembers(player.server).stream().filter(member -> !member.id().equals(self)).toList();
    }

    /** Those of {@code others} with the quest under way, if it is open for the player to join now. */
    private static List<ColonyMember> joinable(ServerPlayer player, Quest quest, List<ColonyMember> others) {
        QuestProgress progress = QuestProgress.get(player.server);
        List<ColonyMember> holders = others.stream().filter(member -> {
            QuestState state = progress.state(member.id(), quest.id());
            return state != null && state.isActive();
        }).toList();
        // asked last: what is offered takes the most work to tell
        return holders.isEmpty() || !QuestStates.joinableNow(player, quest) ? List.of() : holders;
    }
}
