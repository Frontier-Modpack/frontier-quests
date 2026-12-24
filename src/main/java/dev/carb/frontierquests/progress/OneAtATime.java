package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

final class OneAtATime {
    private OneAtATime() {}

    static boolean closedByOthers(MinecraftServer server, QuestProgress prog, UUID player, Quest quest) {
        return quest.oneAtATime() && (takenByAnother(prog, player, quest) || othersWait(server, prog, player, quest) != 0);
    }

    static boolean takenByAnother(QuestProgress prog, UUID player, Quest quest) {
        for (UUID other : prog.ownerIds()) {
            QuestState state = other.equals(player) ? null : prog.state(other, quest.id());
            if (state != null && state.isActive())
                return true;
        }
        return false;
    }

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
