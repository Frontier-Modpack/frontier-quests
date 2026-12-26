package dev.carb.frontierquests.api;

import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.view.QuestInfo;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.net.JournalSync;
import dev.carb.frontierquests.quest.QuestText;
import dev.carb.frontierquests.registry.QuestItems;
import dev.carb.frontierquests.view.QuestViews;
import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

/**
 * Quest pages as players see them, for a mod that shows quests in its own window (a giver's talk window), and the
 * journal kept in step with them. Server thread, online players only, unless a method says otherwise.
 */
public final class QuestJournal {
    private QuestJournal() {}

    /**
     * The pages of the quests this giver offers the player now and of those the player has under way with them, in
     * the order the talk window shows them.
     */
    public static List<QuestView> forGiver(ServerPlayer player, String giverId) {
        return QuestViews.forGiver(player, giverId);
    }

    /** The pages of the giver's offers waiting behind those in front, the freshest first. */
    public static List<QuestView> waitingForGiver(ServerPlayer player, String giverId) {
        return QuestViews.waitingForGiver(player, giverId);
    }

    /** The page of a quest as this player sees it now, whatever its status. */
    public static QuestView page(ServerPlayer player, Quest quest) {
        return QuestViews.page(player, quest);
    }

    /**
     * Adds live notes to the page of a quest: the provider gets the base page and returns the page to show. It must
     * reuse its result until its own data or the base page changes. Call once, during setup.
     */
    public static void registerNotes(String questId, BiFunction<ServerPlayer, QuestInfo, QuestInfo> provider) {
        QuestViews.registerNotes(questId, provider);
    }

    /**
     * Sends the titles that the quest links in these pages need, for pages shown outside the journal. Call before the
     * packet that shows the pages.
     */
    public static void sendRefs(ServerPlayer player, List<QuestView> views) {
        JournalSync.sendRefs(player, views);
    }

    /** Something the player sees in the journal may have changed: it is compared and re-sent at the end of the tick. */
    public static void markDirty(ServerPlayer player) {
        JournalSync.markDirty(player);
    }

    /** The same for everybody online (a giver renamed, a world change every page may show). */
    public static void markAllDirty(MinecraftServer server) {
        JournalSync.markAll(server);
    }

    /** The quest's title in the player's language, with its English text as fallback. Any thread. */
    public static MutableComponent title(Quest quest) {
        return QuestText.title(quest);
    }

    /** The quest's subtitle in the player's language, with its English text as fallback. Any thread. */
    public static MutableComponent subtitle(Quest quest) {
        return QuestText.subtitle(quest);
    }

    /** The translation key of the quest's title. Any thread. */
    public static String titleKey(Quest quest) {
        return QuestText.titleKey(quest);
    }

    /** The quest journal item (registered by Frontier Quests). Any thread, after registration. */
    public static Item journalItem() {
        return QuestItems.QUEST_JOURNAL.get();
    }
}
