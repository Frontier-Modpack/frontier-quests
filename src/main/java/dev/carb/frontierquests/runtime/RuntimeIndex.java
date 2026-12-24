package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.PooledDelivery;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import net.minecraft.server.MinecraftServer;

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
            QuestStarts.clear();
            PeriodicStep.recountAll();
        }
        return current;
    }

    static void clear() {
        index = null;
    }
}
