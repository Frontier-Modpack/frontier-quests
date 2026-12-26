package dev.carb.frontierquests.api.view;

import dev.carb.frontierquests.api.quest.QuestStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.jetbrains.annotations.Nullable;

/**
 * The line the quests tab of the journal has for a collection that asks for a look: a page full and waiting
 * to be shown to its keeper, or pieces found that the player has not looked at yet. At most one for each page; none for a
 * collection not begun, since the Album has no page for it, nor for one already shown.
 *
 * @param page   the page
 * @param pieces the pieces not yet looked at; empty for a page that is only waiting to be shown
 */
public record CollectionNotice(AlbumView.Page page, List<String> pieces) {
    /** The notices of an album, in its order. {@code quests} finds a quest of the journal (null: none); {@code seen} are the pieces looked at. */
    public static List<CollectionNotice> of(AlbumView album, Function<String, @Nullable QuestView> quests, Set<String> seen) {
        List<CollectionNotice> out = new ArrayList<>();
        for (AlbumView.Page page : album.pages()) {
            if (page.shown())
                continue;
            List<String> fresh = found(page, quests).stream().filter(piece -> !seen.contains(piece)).toList();
            if (page.full() || !fresh.isEmpty())
                out.add(new CollectionNotice(page, fresh));
        }
        return out;
    }

    /** The pieces of a page the player has, on the shelf or still to show. */
    public static List<String> found(AlbumView.Page page, Function<String, @Nullable QuestView> quests) {
        return page.pieces().stream().filter(id -> {
            QuestView piece = quests.apply(id);
            return piece != null && !piece.info().teaser()
                    && (piece.dyn().status() == QuestStatus.ACTIVE || piece.dyn().status() == QuestStatus.COMPLETED);
        }).toList();
    }
}
