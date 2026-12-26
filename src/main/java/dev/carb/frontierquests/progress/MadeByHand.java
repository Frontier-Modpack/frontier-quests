package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.match.RegistryMatcher;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.task.DeliverTask;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.item.Item;

/**
 * Which items the made-by-hand credit keeps ({@link OwnerData#made}): only those that a {@code made_by_self} delivery of
 * the book asks for, so a station that tells of everything it makes (a bench, a board) does not fill the save with
 * planks and nails. Worked out once per book; the book is swapped whole on a reload.
 */
public final class MadeByHand {
    private static QuestBook book;
    private static List<RegistryMatcher<Item>> wanted = List.of();

    private MadeByHand() {}

    public static boolean wanted(Holder<Item> item) {
        for (RegistryMatcher<Item> m : wantedNow())
            if (m.matches(item))
                return true;
        return false;
    }

    private static synchronized List<RegistryMatcher<Item>> wantedNow() {
        QuestBook now = Quests.book();
        if (now != book) {
            List<RegistryMatcher<Item>> out = new ArrayList<>();
            for (Quest quest : now.quests())
                for (var task : quest.tasks())
                    if (task.def() instanceof DeliverTask d && d.madeBySelf() && !out.contains(d.item().item()))
                        out.add(d.item().item());
            wanted = List.copyOf(out);
            book = now;
        }
        return wanted;
    }
}
