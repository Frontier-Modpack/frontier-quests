package dev.carb.frontierquests.api.view;

import dev.carb.frontierquests.api.quest.QuestStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.jetbrains.annotations.Nullable;

public record CollectionNotice(AlbumView.Page page, List<String> pieces) {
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

    public static List<String> found(AlbumView.Page page, Function<String, @Nullable QuestView> quests) {
        return page.pieces().stream().filter(id -> {
            QuestView piece = quests.apply(id);
            return piece != null && !piece.info().teaser()
                    && (piece.dyn().status() == QuestStatus.ACTIVE || piece.dyn().status() == QuestStatus.COMPLETED);
        }).toList();
    }
}
