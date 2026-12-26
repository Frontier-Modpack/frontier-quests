package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/**
 * The outside parties the quest state machine talks to: the clock used for repeats and idle days, the runtime that
 * indexes active tasks ({@link StateListener}) and the journal sync ({@link QuestStates.ChangeObserver}). Set once
 * at mod construction (the clock also by game tests), not per world, so nothing here outlives a server.
 */
final class StateHooks {
    private static QuestStates.Clock clock = QuestStates.WORLD_CLOCK;
    private static StateListener listener = null;
    private static QuestStates.ChangeObserver observer = null;

    private StateHooks() {}

    static QuestStates.Clock clock() {
        return clock;
    }

    static void setClock(QuestStates.Clock newClock) {
        clock = newClock;
    }

    static void setListener(StateListener newListener) {
        listener = newListener;
    }

    static void setObserver(QuestStates.ChangeObserver newObserver) {
        observer = newObserver;
    }

    /** Tells the observer (the journal sync) that an owner's quests changed; the chapters read from them are read again. */
    static void changed(MinecraftServer server, UUID owner) {
        StoryProgress.forget();
        if (observer != null)
            observer.changed(server, owner);
    }

    static void activated(MinecraftServer server, UUID owner, Quest quest) {
        if (listener != null)
            listener.activated(server, owner, quest);
    }

    static void deactivated(MinecraftServer server, UUID owner, Quest quest) {
        if (listener != null)
            listener.deactivated(server, owner, quest);
    }
}
