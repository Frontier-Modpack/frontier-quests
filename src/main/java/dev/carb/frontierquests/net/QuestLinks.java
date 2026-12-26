package dev.carb.frontierquests.net;

import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestText;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.view.QuestInfo;
import dev.carb.frontierquests.api.view.QuestRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The titles a client needs for the {@code <quest:id>} links in the pages it is sent: a page can link to a quest the
 * player has no page for, and the link shows that quest's title. Each title is sent to a player once.
 */
final class QuestLinks {
    private static final Pattern QUEST_LINK = Pattern.compile("<quest:([^>\\s]+)>");

    private QuestLinks() {}

    /**
     * Titles of the quests that these pages link to, that the player has no page for ({@code present}) and that were
     * not sent yet ({@code sent}, which gets the new ones).
     */
    static List<QuestRef> newRefs(List<QuestInfo> infos, Set<String> present, Set<String> sent) {
        List<QuestRef> out = new ArrayList<>();
        for (QuestInfo info : infos) {
            scan(info.description(), present, sent, out);
            scan(info.subtitle(), present, sent, out);
            for (var task : info.tasks())
                task.title().ifPresent(t -> scan(t, present, sent, out));
        }
        return out;
    }

    private static void scan(String text, Set<String> present, Set<String> sent, List<QuestRef> out) {
        if (text.indexOf("<quest:") < 0)
            return;
        Matcher m = QUEST_LINK.matcher(text);
        while (m.find()) {
            String id = m.group(1);
            Quest quest = Quests.book().quest(id);
            if (quest != null && !present.contains(id) && sent.add(id))
                out.add(new QuestRef(id, QuestText.base(quest.line(), id), quest.title()));
        }
    }
}
