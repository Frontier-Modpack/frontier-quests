package dev.carb.frontierquests.api.view;

import dev.carb.frontierquests.api.quest.QuestStatus;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;

/**
 * The open choices among the quests a giver shows: the OFFERED pages of one choice ({@link QuestInfo#choice}), at
 * least two of them in
 * the same list, are one offer, a {@link Group}; a single one left is an ordinary offer. Pure: the talk window, the
 * accept-all of the townsfolk and the game tests read the same groups from the pages the server sent.
 */
public final class OfferChoices {
    private OfferChoices() {}

    /** One choice offered as one: its texts and the pages of its answers, in the order of the list. */
    public record Group(ChoiceInfo choice, List<QuestView> answers) {
        public String id() {
            return choice.id();
        }

        /** Whether one of the answers is this quest. */
        public boolean has(String questId) {
            for (QuestView answer : answers)
                if (answer.id().equals(questId))
                    return true;
            return false;
        }

        /**
         * The choice drawn as a page: its title, subtitle and description, the icon of the choice (else of the first
         * answer), the giver of the answers, no tasks and no rewards, OFFERED. Its id is the choice's, never a quest's.
         */
        public QuestView page() {
            QuestInfo first = answers.get(0).info();
            boolean main = answers.stream().anyMatch(answer -> answer.info().main());
            boolean together = answers.stream().anyMatch(answer -> answer.info().together());
            ItemStack icon = choice.icon().isEmpty() ? first.icon() : choice.icon();
            QuestInfo info = new QuestInfo(choice.id(), choice.keyBase(), first.giver(), main, false, false, false,
                    choice.title(), choice.subtitle(), choice.description(), icon, List.of(), List.of(), false, "", together);
            return new QuestView(info, answers.get(0).dyn());
        }
    }

    /** The open choices of a list of pages, in the order their first answer comes. */
    public static List<Group> groups(List<QuestView> views) {
        Map<String, List<QuestView>> byChoice = new LinkedHashMap<>();
        Map<String, ChoiceInfo> infos = new LinkedHashMap<>();
        for (QuestView view : views) {
            Optional<ChoiceInfo> choice = view.info().choice();
            if (choice.isPresent() && view.dyn().status() == QuestStatus.OFFERED && !view.info().teaser()) {
                byChoice.computeIfAbsent(choice.get().id(), k -> new ArrayList<>()).add(view);
                infos.putIfAbsent(choice.get().id(), choice.get());
            }
        }
        List<Group> out = new ArrayList<>();
        byChoice.forEach((id, answers) -> {
            if (answers.size() >= 2)
                out.add(new Group(infos.get(id), List.copyOf(answers)));
        });
        return out;
    }

    /** The open choice of the list this quest is an answer of, if any. */
    public static Optional<Group> of(List<QuestView> views, String questId) {
        for (Group group : groups(views))
            if (group.has(questId))
                return Optional.of(group);
        return Optional.empty();
    }
}
