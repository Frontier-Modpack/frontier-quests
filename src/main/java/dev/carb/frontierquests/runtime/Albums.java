package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

public final class Albums {
    private Albums() {}

    static void pieceFound(ServerPlayer player, Quest piece) {
        QuestBook.Album album = Quests.book().albumWithPiece(piece);
        if (album != null)
            open(player, album);
    }

    static void openPagesOfPiecesHeld(ServerPlayer player) {
        for (QuestBook.Album album : Quests.book().albums())
            for (Quest piece : album.pieces())
                if (QuestStates.status(player, piece) == QuestStatus.ACTIVE || QuestStates.status(player, piece) == QuestStatus.COMPLETED) {
                    open(player, album);
                    break;
                }
    }

    private static void open(ServerPlayer player, QuestBook.Album album) {
        Quest page = album.collector();
        if (!page.hasStart() || QuestStates.hasReceived(player, page) || QuestStates.status(player, page) != QuestStatus.LOCKED)
            return;
        QuestStarts.startIfEligible(player, new ActiveTasks.Start(page, 1.0));
    }

    public static List<Quest> toShow(ServerPlayer player, String giver) {
        List<Quest> out = new ArrayList<>();
        for (Quest quest : QuestStates.active(player, giver))
            if (Quests.book().isAlbumPage(quest) && quest.giver().filter(g -> Givers.answersFor(giver, g)).isPresent()
                    && QuestStates.areTasksDone(player.server, player.getUUID(), quest))
                out.add(quest);
        return out;
    }

    public static List<Quest> show(ServerPlayer player, String giver) {
        List<Quest> shown = new ArrayList<>();
        for (Quest page : toShow(player, giver))
            if (QuestStates.complete(player, page.id()) == CompleteResult.OK)
                shown.add(page);
        return shown;
    }
}
