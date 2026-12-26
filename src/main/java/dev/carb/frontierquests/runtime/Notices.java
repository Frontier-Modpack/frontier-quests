package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.find.QuestFinds;
import dev.carb.frontierquests.net.JournalPackets;
import dev.carb.frontierquests.net.QuestNet;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestText;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * The chat lines the engine sends when a quest is accepted or completed, with the toasts that go with them. A quest of
 * the Album (a collection) has neither: a page turning when a piece is found, nothing when it closes.
 */
public final class Notices {
    private Notices() {}

    /** The quest's title, gold for a mission of the story (the main field without a story file). */
    private static Component title(ServerPlayer player, Quest quest) {
        return QuestText.title(quest).withStyle(dev.carb.frontierquests.progress.QuestStates.isMission(player, quest)
                ? ChatFormatting.GOLD : ChatFormatting.YELLOW);
    }

    static void accepted(ServerPlayer player, Quest quest) {
        if (quest.fixed() || quest.hidden()) return;      // handed over by the game, or never seen: no chat line, no toast
        if (quest.collection()) {   // a piece or a page of the Album: only the sound of a page, no line, no toast
            player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 1.1f);
            return;
        }
        player.sendSystemMessage(Component.translatable("frontier_quests.message.accepted", title(player, quest)));
        QuestNet.toast(player, QuestFinds.isFinding(player)
                ? JournalPackets.ToastKind.FOUND : JournalPackets.ToastKind.ACCEPTED, quest);
    }

    static void completed(ServerPlayer player, Quest quest) {
        if (quest.fixed() || quest.hidden() || quest.collection()) return;   // the Album says it: the piece fills its place
        player.sendSystemMessage(Component.translatable("frontier_quests.message.completed", title(player, quest)));
        QuestNet.toast(player, JournalPackets.ToastKind.COMPLETED, quest);
    }

    static void completedWhileAway(ServerPlayer player, Quest quest) {
        if (quest.hidden() || quest.collection()) return;
        player.sendSystemMessage(Component.translatable("frontier_quests.message.completed_away", title(player, quest)));
    }

    /** A newly reached place: a toast, without adding a chat line. */
    static void locationCompleted(ServerPlayer player, Quest quest, int task) {
        if (quest.hidden()) return;
        QuestNet.taskToast(player, quest, task);
    }

    public static void item(ServerPlayer player, ItemStack stack, boolean dropped) {
        player.sendSystemMessage(Component.translatable("frontier_quests.message.reward_item", stack.getCount(), stack.getHoverName()));
        if (dropped)
            player.sendSystemMessage(Component.translatable("frontier_quests.message.reward_dropped"));
    }

    public static void xp(ServerPlayer player, int amount, boolean levels) {
        player.sendSystemMessage(Component.translatable(levels ? "frontier_quests.message.reward_levels"
                : "frontier_quests.message.reward_xp", amount));
    }
}
