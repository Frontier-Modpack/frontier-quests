package dev.carb.frontierquests.view;

import dev.carb.frontierquests.net.JournalSync;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class Pins {
    private static final Set<UUID> PIN_EVERY = ConcurrentHashMap.newKeySet();

    private Pins() {}

    public static void pinEvery(ServerPlayer player, boolean every) {
        if (every)
            PIN_EVERY.add(player.getUUID());
        else
            PIN_EVERY.remove(player.getUUID());
    }

    public static void forget(UUID player) {
        PIN_EVERY.remove(player);
    }

    public static List<String> valid(ServerPlayer player) {
        QuestProgress progress = QuestProgress.get(player.server);
        List<String> out = new ArrayList<>();
        for (String id : progress.pins(player.getUUID())) {
            Quest quest = Quests.book().quest(id);
            if (QuestStates.status(player, id) == QuestStatus.ACTIVE && (quest == null || !quest.collection()))
                out.add(id);
            else
                progress.unpin(player.getUUID(), id);
        }
        return out;
    }

    public static boolean pin(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        if (QuestStates.status(player, questId) != QuestStatus.ACTIVE || quest != null && quest.collection())
            return false;
        valid(player);
        boolean pinned = QuestProgress.get(player.server).pin(player.getUUID(), questId);
        if (pinned)
            JournalSync.markDirty(player);
        return pinned;
    }

    public static boolean unpin(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        if (quest != null && quest.fixed() && QuestStates.status(player, questId) == QuestStatus.ACTIVE)
            return false;
        boolean removed = QuestProgress.get(player.server).unpin(player.getUUID(), questId);
        if (removed)
            JournalSync.markDirty(player);
        return removed;
    }

    public static void autoPin(ServerPlayer player, Quest quest) {
        if (quest.hidden())
            return;
        if (quest.fixed()) {
            valid(player);
            QuestProgress.get(player.server).pinFirst(player.getUUID(), quest.id());
            JournalSync.markDirty(player);
            return;
        }
        if (!dev.carb.frontierquests.progress.QuestStates.isMission(player, quest) && !PIN_EVERY.contains(player.getUUID()) || quest.pin() != Quest.PinMode.AUTO || quest.collection())
            return;
        valid(player);
        QuestProgress.get(player.server).pin(player.getUUID(), quest.id());
        JournalSync.markDirty(player);
    }

    public static void unpin(ServerPlayer player, Quest quest) {
        QuestProgress.get(player.server).unpin(player.getUUID(), quest.id());
        JournalSync.markDirty(player);
    }

    public static List<Quest> pinned(ServerPlayer player) {
        List<Quest> out = new ArrayList<>();
        for (String id : valid(player)) {
            Quest quest = Quests.book().quest(id);
            if (quest != null)
                out.add(quest);
        }
        return out;
    }
}
