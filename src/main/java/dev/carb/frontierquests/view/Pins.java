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

/**
 * The quests pinned to a player's HUD: at most {@link QuestProgress#MAX_PINS}, only active ones. Only a main quest
 * ({@code main: true}) that becomes active is pinned by itself, if there is room ({@code pin: auto}); every other quest
 * waits in the journal until the player pins it, unless their client option
 * {@code pinEveryQuest} asks to pin them all. A completed quest is unpinned.
 */
public final class Pins {
    /** Players who chose to pin every quest they accept (client option {@code pinEveryQuest}); kept while online. */
    private static final Set<UUID> PIN_EVERY = ConcurrentHashMap.newKeySet();

    private Pins() {}

    /** The player's client says whether every quest pins itself or only the main ones (at login and when changed). */
    public static void pinEvery(ServerPlayer player, boolean every) {
        if (every)
            PIN_EVERY.add(player.getUUID());
        else
            PIN_EVERY.remove(player.getUUID());
    }

    public static void forget(UUID player) {
        PIN_EVERY.remove(player);
    }

    /** The pins of the player that are still active quests; stale ones (completed, abandoned, removed) are dropped. */
    public static List<String> valid(ServerPlayer player) {
        QuestProgress progress = QuestProgress.get(player.server);
        List<String> out = new ArrayList<>();
        for (String id : progress.pins(player.getUUID())) {
            Quest quest = Quests.book().quest(id);   // a collection pinned before the Album leaves the HUD
            if (QuestStates.status(player, id) == QuestStatus.ACTIVE && (quest == null || !quest.collection()))
                out.add(id);
            else
                progress.unpin(player.getUUID(), id);
        }
        return out;
    }

    /** Pins an active quest by hand; false if it is not active, already pinned, or the HUD is full. */
    public static boolean pin(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        if (QuestStates.status(player, questId) != QuestStatus.ACTIVE || quest != null && quest.collection())
            return false;       // the Album is never on the HUD
        valid(player);
        boolean pinned = QuestProgress.get(player.server).pin(player.getUUID(), questId);
        if (pinned)
            JournalSync.markDirty(player);
        return pinned;
    }

    public static boolean unpin(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        if (quest != null && quest.fixed() && QuestStates.status(player, questId) == QuestStatus.ACTIVE)
            return false;       // a fixed quest stays pinned until it closes
        boolean removed = QuestProgress.get(player.server).unpin(player.getUUID(), questId);
        if (removed)
            JournalSync.markDirty(player);
        return removed;
    }

    /** A quest just became active for the player: pin it on their HUD if it is a main quest. */
    public static void autoPin(ServerPlayer player, Quest quest) {
        if (quest.hidden())         // never seen, never on the HUD
            return;
        if (quest.fixed()) {        // first on the HUD, even if it is full
            valid(player);
            QuestProgress.get(player.server).pinFirst(player.getUUID(), quest.id());
            JournalSync.markDirty(player);
            return;
        }
        // a mission of the story pins itself (the main field without a story file)
        if (!dev.carb.frontierquests.progress.QuestStates.isMission(player, quest) && !PIN_EVERY.contains(player.getUUID()) || quest.pin() != Quest.PinMode.AUTO || quest.collection())   // a collection waits in its part of the journal
            return;
        valid(player);
        QuestProgress.get(player.server).pin(player.getUUID(), quest.id());
        JournalSync.markDirty(player);
    }

    /** A quest was completed: take it off the player's HUD. */
    public static void unpin(ServerPlayer player, Quest quest) {
        QuestProgress.get(player.server).unpin(player.getUUID(), quest.id());
        JournalSync.markDirty(player);
    }

    /** The quest ids the player has pinned and active, resolved to quests (for tests and tools). */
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
