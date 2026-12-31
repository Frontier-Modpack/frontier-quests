package dev.carb.frontierquests.net;

import dev.carb.frontierquests.api.event.ChapterOpenedEvent;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.StoryProgress;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.story.Stories;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;

/**
 * Sends the chapter card to who reaches a chapter. A card that something holds back
 * ({@link dev.carb.frontierquests.api.ChapterCardHold}), or of a player who is offline, is marked in his saved data and
 * sent later: only the mark is kept, the card is always the one of the chapter reached by then. Server thread only.
 */
public final class ChapterNotices {
    private static final List<Predicate<ServerPlayer>> HOLDS = new ArrayList<>();

    private ChapterNotices() {}

    /** See {@link dev.carb.frontierquests.api.ChapterCardHold#holdWhile}. */
    public static void holdWhile(Predicate<ServerPlayer> busy) {
        HOLDS.add(busy);
    }

    static void onOpened(ChapterOpenedEvent event) {
        card(Quests.book().story().story(), event.getNumber()).ifPresent(card -> {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(event.getOwner());
            if (player != null)
                show(player, card);
            else
                StoryProgress.holdCard(QuestProgress.get(event.getServer()), event.getOwner(), true);
        });
    }

    /** See {@link dev.carb.frontierquests.api.ChapterCardHold#release}. */
    public static void release(ServerPlayer player) {
        QuestProgress prog = QuestProgress.get(player.server);
        if (!StoryProgress.cardHeld(prog, player.getUUID()))
            return;
        card(Quests.book().story().story(), StoryProgress.reached(prog, player.getUUID())).ifPresentOrElse(
                card -> show(player, card), () -> StoryProgress.holdCard(prog, player.getUUID(), false));
    }

    private static void show(ServerPlayer player, JournalPackets.ChapterToast card) {
        boolean held = HOLDS.stream().anyMatch(busy -> busy.test(player));
        StoryProgress.holdCard(QuestProgress.get(player.server), player.getUUID(), held);
        if (!held)
            Net.send(player, card);
    }

    /**
     * The card of the chapter {@code number}. Past the last one: that the story goes on, if the file says there is more to
     * come; nothing for a story that is over.
     */
    public static Optional<JournalPackets.ChapterToast> card(Story story, int number) {
        if (number < story.chapters().size()) {
            Chapter chapter = story.chapters().get(number);
            return Optional.of(new JournalPackets.ChapterToast(number, Stories.chapterKey(chapter.id()), chapter.title(), false));
        }
        return story.moreToCome() ? Optional.of(JournalPackets.ChapterToast.moreToCome(number)) : Optional.empty();
    }
}
