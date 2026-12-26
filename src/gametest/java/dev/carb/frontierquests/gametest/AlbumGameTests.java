package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.view.AlbumView;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.view.JournalView;
import dev.carb.frontierquests.view.Pins;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

/**
 * The Album of the journal: the collections are out of the quest book.
 * A page is never offered and opens with its first piece found; its missing pieces wait greyed with their label; nobody
 * marks it, pins it or counts it among the side quests; its prize is taken only by showing the full page to its keeper,
 * never at the Deliver button; a page under way in an older world keeps its pieces, and a page whose piece the player
 * already had opens at login.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class AlbumGameTests {
    private static final String BOX = "collections/test_album_box", FOUND = "collections/test_album_found",
            OTHER = "collections/test_album_other", QUIET = "collections/test_album_quiet",
            RIBBONS = "collections/test_album_ribbons", PRIZE = "collections/test_album_prize";
    private static final String KEEPER = "test_album_npc", RIBBON_KEEPER = "test_album_keeper";

    @Nullable
    private static QuestView view(ServerPlayer player, String id) {
        for (QuestView view : JournalView.of(player).quests())
            if (view.id().equals(id))
                return view;
        return null;
    }

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);   // an op in creative edits the book and sees every quest in full
        p.getInventory().clearContent();
        return p;
    }

    private static List<String> ids(List<Quest> quests) {
        return quests.stream().map(Quest::id).toList();
    }

    @GameTest(template = "empty", batch = "frontier_quests_album")
    public static void pageOpensWithTheFirstPieceAndNobodyOffersIt(GameTestHelper h) {
        ServerPlayer p = player(h);
        try {
            h.assertValueEqual(QuestStates.status(p, BOX), QuestStatus.LOCKED, "nobody offers a page");
            h.assertTrue(QuestStates.offered(p, KEEPER).stream().noneMatch(Quest::collection)
                    && QuestStates.waiting(p, KEEPER).stream().noneMatch(Quest::collection), "no collection offered nor waiting");
            h.assertTrue(JournalView.of(p).album().pages().isEmpty() && view(p, OTHER) == null, "no page before the first piece");

            p.getInventory().setItem(0, new ItemStack(Items.EMERALD));
            QuestRuntime.tick(p.server, List.of(p), 10);
            QuestRuntime.tick(p.server, List.of(p), 20);
            h.assertValueEqual(QuestStates.status(p, BOX), QuestStatus.ACTIVE, "the first piece found opens its page");
            h.assertValueEqual(QuestStates.status(p, FOUND), QuestStatus.ACTIVE, "and the piece is on it");
            h.assertValueEqual(QuestStates.status(p, QUIET), QuestStatus.ACTIVE, "a piece that starts with the page starts");
            h.assertValueEqual(QuestStates.status(p, OTHER), QuestStatus.LOCKED, "the other piece is still to find");
            QuestView other = view(p, OTHER);
            h.assertTrue(other != null && other.info().teaser() && other.info().found(), "the missing piece is greyed");
            h.assertValueEqual(other.info().subtitle(), "Up the hill", "with its label");
            AlbumView.Page page = JournalView.of(p).album().page(BOX);
            h.assertTrue(page != null && page.pieces().equals(List.of(FOUND, OTHER, QUIET)) && !page.full() && !page.shown(),
                    "the Album has the page with its three pieces: " + page);
            h.assertValueEqual(page.giver(), KEEPER, "kept by its giver");

            h.assertTrue(!Pins.pin(p, BOX) && Pins.pinned(p).isEmpty(), "the Album is never on the HUD");
            h.assertValueEqual(FrontierQuestsApi.get().sideQuests(p), 0, "pages and pieces are not side quests");
            h.assertTrue(FrontierQuestsApi.get().offered(p, KEEPER).isEmpty(), "and nothing is offered for the mark over the keeper");
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_album")
    public static void prizeOnlyByShowingTheFullPageToItsKeeper(GameTestHelper h) {
        ServerPlayer p = player(h);
        FrontierQuestsApi api = FrontierQuestsApi.get();
        try {
            QuestStates.give(p, BOX);
            QuestStates.complete(p, FOUND);
            QuestStates.complete(p, OTHER);
            QuestRuntime.tick(p.server, List.of(p), 40);
            h.assertTrue(api.albumToShow(p, KEEPER).isEmpty(), "a page with a place empty is not shown");
            h.assertTrue(api.showAlbum(p, KEEPER).isEmpty(), "and showing it gives nothing");

            QuestStates.complete(p, QUIET);
            QuestRuntime.tick(p.server, List.of(p), 60);
            h.assertTrue(QuestStates.areTasksDone(p.server, p.getUUID(), dev.carb.frontierquests.quest.Quests.book().quest(BOX)),
                    "every place filled");
            h.assertValueEqual(QuestStates.status(p, BOX), QuestStatus.ACTIVE, "a full page waits to be shown");
            h.assertTrue(JournalView.of(p).album().page(BOX).full(), "the Album says it is full");
            h.assertTrue(api.albumToShow(p, RIBBON_KEEPER).isEmpty(), "another keeper has nothing to see");
            h.assertTrue(api.deliverPreview(p, KEEPER).stream().noneMatch(pr -> pr.quest().id().equals(BOX)),
                    "the Deliver button does not list a page");
            api.deliver(p, KEEPER);
            h.assertValueEqual(QuestStates.status(p, BOX), QuestStatus.ACTIVE, "nor closes it");

            h.assertValueEqual(ids(api.albumToShow(p, KEEPER)), List.of(BOX), "its keeper can see it");
            h.assertValueEqual(ids(api.showAlbum(p, KEEPER)), List.of(BOX), "shown to its keeper");
            h.assertValueEqual(QuestStates.status(p, BOX), QuestStatus.COMPLETED, "the page is closed");
            h.assertValueEqual(p.getInventory().countItem(Items.STICK), 3, "with its prize");
            AlbumView.Page page = JournalView.of(p).album().page(BOX);
            h.assertTrue(page != null && page.shown() && !page.full(), "and stays in the Album, shown");
            h.assertTrue(api.showAlbum(p, KEEPER).isEmpty(), "the prize comes once");
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    /**
     * A world from before the Album: a page taken from its giver and under way, with one piece in place and its pin on the
     * HUD; a prize piece the player showed before its page existed. At login the page under way keeps its pieces and
     * leaves the HUD; the page of the prize opens, full, and waits to be shown.
     */
    @GameTest(template = "empty", batch = "frontier_quests_album")
    public static void pagesOfAnOlderWorldKeepTheirPieces(GameTestHelper h) {
        ServerPlayer p = player(h);
        FrontierQuestsApi api = FrontierQuestsApi.get();
        try {
            QuestStates.give(p, BOX);                       // taken from its giver in the old world
            QuestStates.complete(p, FOUND);
            QuestProgress.get(p.server).pin(p.getUUID(), BOX);
            QuestStates.complete(p, PRIZE);                 // shown before its page existed: nothing opened it
            h.assertValueEqual(QuestStates.status(p, RIBBONS), QuestStatus.LOCKED, "the prize page was never opened");

            QuestRuntime.onLogin(p);
            QuestRuntime.tick(p.server, List.of(p), 80);
            h.assertValueEqual(QuestStates.status(p, BOX), QuestStatus.ACTIVE, "the page under way stays under way");
            h.assertValueEqual(QuestStates.status(p, FOUND), QuestStatus.COMPLETED, "its piece stays in place");
            h.assertTrue(!Pins.valid(p).contains(BOX), "and its pin leaves the HUD");
            h.assertValueEqual(QuestStates.status(p, RIBBONS), QuestStatus.ACTIVE, "the page of a piece already had opens");
            AlbumView album = JournalView.of(p).album();
            h.assertTrue(album.page(BOX) != null && album.page(RIBBONS) != null, "both pages in the Album: " + album);
            h.assertTrue(album.page(RIBBONS).full(), "the prize page is full");
            h.assertValueEqual(ids(api.albumToShow(p, RIBBON_KEEPER)), List.of(RIBBONS), "its prize waits for its keeper");
            h.assertValueEqual(ids(api.showAlbum(p, RIBBON_KEEPER)), List.of(RIBBONS), "and comes when it is shown");
            h.assertValueEqual(p.getInventory().countItem(Items.STICK), 1, "no prize lost");
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }
}
