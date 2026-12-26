package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.PooledDelivery;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import net.minecraft.server.MinecraftServer;

/**
 * Owns the one {@link ActiveTasks} of the running server. It is built on first use and built again whenever the quest
 * book (a {@code /reload}) or the server changed since; {@link #clear} drops it when the server stops, so the index
 * of one world never reaches the next.
 */
final class RuntimeIndex {
    private static ActiveTasks index;

    private RuntimeIndex() {}

    static ActiveTasks get(MinecraftServer server) {
        QuestBook book = Quests.book();
        ActiveTasks current = index;
        if (current == null || !current.isFor(server, book)) {
            current = new ActiveTasks(server, book);
            index = current;
            PooledDelivery.restore(server);
            QuestStarts.clear();           // the starts it remembers are the old index's objects
            PeriodicStep.recountAll();     // state tasks of the quests that were active must be looked at again
        }
        return current;
    }

    static void clear() {
        index = null;
    }
}
