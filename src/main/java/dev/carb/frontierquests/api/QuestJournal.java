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

public final class QuestJournal {
    private QuestJournal() {}

    public static List<QuestView> forGiver(ServerPlayer player, String giverId) {
        return QuestViews.forGiver(player, giverId);
    }

    public static List<QuestView> waitingForGiver(ServerPlayer player, String giverId) {
        return QuestViews.waitingForGiver(player, giverId);
    }

    public static QuestView page(ServerPlayer player, Quest quest) {
        return QuestViews.page(player, quest);
    }

    public static void registerNotes(String questId, BiFunction<ServerPlayer, QuestInfo, QuestInfo> provider) {
        QuestViews.registerNotes(questId, provider);
    }

    public static void sendRefs(ServerPlayer player, List<QuestView> views) {
        JournalSync.sendRefs(player, views);
    }

    public static void markDirty(ServerPlayer player) {
        JournalSync.markDirty(player);
    }

    public static void markAllDirty(MinecraftServer server) {
        JournalSync.markAll(server);
    }

    public static MutableComponent title(Quest quest) {
        return QuestText.title(quest);
    }

    public static MutableComponent subtitle(Quest quest) {
        return QuestText.subtitle(quest);
    }

    public static String titleKey(Quest quest) {
        return QuestText.titleKey(quest);
    }

    public static Item journalItem() {
        return QuestItems.QUEST_JOURNAL.get();
    }
}
