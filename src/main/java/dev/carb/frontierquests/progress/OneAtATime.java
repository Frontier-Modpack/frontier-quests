package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/**
 * The quests done by one player at a time ({@code one_at_a_time}, see {@link Quest#oneAtATime()}): what
 * the other players' runs mean for one player. Taken by somebody, the quest is his until he finishes or abandons it;
 * finished, a repeatable waits out its repeat for everybody and one that does not repeat is closed for everybody. A player
 * who is only offline keeps the quest: the simplest rule, and he finds it where he left it. Reads only.
 */
final class OneAtATime {
    private OneAtATime() {}

    /** Whether the quest is closed to this player by the others: under way for somebody else, or still in their repeat. */
    static boolean closedByOthers(MinecraftServer server, QuestProgress prog, UUID player, Quest quest) {
        return quest.oneAtATime() && (takenByAnother(prog, player, quest) || othersWait(server, prog, player, quest) != 0);
    }

    /** Whether another player has the quest under way. */
    static boolean takenByAnother(QuestProgress prog, UUID player, Quest quest) {
        for (UUID other : prog.ownerIds()) {
            QuestState state = other.equals(player) ? null : prog.state(other, quest.id());
            if (state != null && state.isActive())
                return true;
        }
        return false;
    }

    /**
     * The ticks the others' runs keep the quest closed to this player: the longest repeat wait of their completed runs
     * ({@link QuestStates#NEVER} for a quest that does not repeat, once somebody finished it), 0 when none does.
     */
    static long othersWait(MinecraftServer server, QuestProgress prog, UUID player, Quest quest) {
        long wait = 0;
        for (UUID other : prog.ownerIds()) {
            QuestState state = other.equals(player) ? null : prog.state(other, quest.id());
            if (state == null || state.isActive() || state.completions() == 0)
                continue;
            long theirs = QuestAvailability.repeatWait(server, quest, state);
            if (theirs == QuestStates.NEVER)
                return QuestStates.NEVER;
            wait = Math.max(wait, theirs);
        }
        return wait;
    }
}
