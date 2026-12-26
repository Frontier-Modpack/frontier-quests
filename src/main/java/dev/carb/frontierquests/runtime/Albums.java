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

/**
 * The Album of the journal: the collections left the quest book. A
 * page is the quest that collects ({@link QuestBook.Album#collector}), its places are the pieces. Nobody offers a page:
 * it opens by itself with the first piece found, by its own {@code start} (the pieces' items, or its requirements for
 * the pages whose pieces are jobs rather than things) or, here, when one of its pieces is
 * already the player's (a piece shown to somebody before the page existed, a piece of an older world). The prize of a
 * full page is taken by showing the album to its giver ({@link #show}): the Deliver button never closes a page.
 */
public final class Albums {
    private Albums() {}

    /** A piece was just given to the player: its page opens too, if it was not open yet. */
    static void pieceFound(ServerPlayer player, Quest piece) {
        QuestBook.Album album = Quests.book().albumWithPiece(piece);
        if (album != null)
            open(player, album);
    }

    /** At login: every page one of whose pieces the player already has (a world from before the Album). */
    static void openPagesOfPiecesHeld(ServerPlayer player) {
        for (QuestBook.Album album : Quests.book().albums())
            for (Quest piece : album.pieces())
                if (QuestStates.status(player, piece) == QuestStatus.ACTIVE || QuestStates.status(player, piece) == QuestStatus.COMPLETED) {
                    open(player, album);
                    break;
                }
    }

    /** Gives the page once, if it opens by itself ({@code start}) and its requirements hold; quiet but for its sound. */
    private static void open(ServerPlayer player, QuestBook.Album album) {
        Quest page = album.collector();
        if (!page.hasStart() || QuestStates.hasReceived(player, page) || QuestStates.status(player, page) != QuestStatus.LOCKED)
            return;
        QuestStarts.startIfEligible(player, new ActiveTasks.Start(page, 1.0));
    }

    /** The full pages of this giver that the player can show now: open, every place filled, the prize not yet taken. */
    public static List<Quest> toShow(ServerPlayer player, String giver) {
        List<Quest> out = new ArrayList<>();
        for (Quest quest : QuestStates.active(player, giver))
            if (Quests.book().isAlbumPage(quest) && quest.giver().filter(g -> Givers.answersFor(giver, g)).isPresent()
                    && QuestStates.areTasksDone(player.server, player.getUUID(), quest))
                out.add(quest);
        return out;
    }

    /** Shows the album to the giver: each full page of his closes with its prize (rewards as for any quest). */
    public static List<Quest> show(ServerPlayer player, String giver) {
        List<Quest> shown = new ArrayList<>();
        for (Quest page : toShow(player, giver))
            if (QuestStates.complete(player, page.id()) == CompleteResult.OK)
                shown.add(page);
        return shown;
    }
}
